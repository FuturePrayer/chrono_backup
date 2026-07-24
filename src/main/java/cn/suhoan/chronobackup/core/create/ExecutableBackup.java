/*
 * A simple backup mod for Fabric
 * Copyright (C)  2022   Szum123321
 * Modifications Copyright (C) 2026 suhoan
 * This is a derivative work of Textile Backup by Szum123321.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package cn.suhoan.chronobackup.core.create;

import net.minecraft.server.MinecraftServer;
import net.minecraft.commands.CommandSourceStack;
import cn.suhoan.chronobackup.Globals;
import cn.suhoan.chronobackup.ChronoBackup;
import cn.suhoan.chronobackup.ChronoLogger;
import cn.suhoan.chronobackup.config.ConfigHelper;
import cn.suhoan.chronobackup.core.ActionInitiator;
import cn.suhoan.chronobackup.core.Cleanup;
import cn.suhoan.chronobackup.core.Utilities;
import cn.suhoan.chronobackup.core.WorldSavingState;
import cn.suhoan.chronobackup.core.create.compressors.ParallelZipCompressor;
import cn.suhoan.chronobackup.core.create.compressors.ZipCompressor;
import cn.suhoan.chronobackup.core.create.compressors.tar.AbstractTarArchiver;
import cn.suhoan.chronobackup.core.create.compressors.tar.ParallelBZip2Compressor;
import cn.suhoan.chronobackup.core.create.compressors.tar.ParallelGzipCompressor;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;

public record ExecutableBackup(@NotNull MinecraftServer server,
                            CommandSourceStack commandSource,
                            ActionInitiator initiator,
                            boolean save,
                            boolean cleanup,
                            String comment,
                            LocalDateTime startDate) implements Callable<Void> {

    private final static ChronoLogger log = new ChronoLogger(ChronoBackup.MOD_NAME);
    private final static ConfigHelper config = ConfigHelper.INSTANCE;

    public boolean startedByPlayer() {
        return initiator == ActionInitiator.Player;
    }

    public void announce() {
        if(config.get().broadcastBackupStart) {
            Utilities.notifyPlayers(server,
                    "Warning! Server backup will begin shortly. You may experience some lag."
            );
        } else {
            log.sendInfoAL(this, "Warning! Server backup will begin shortly. You may experience some lag.");
        }

        StringBuilder builder = new StringBuilder();

        builder.append("Backup started ");

        builder.append(initiator.getPrefix());

        if(startedByPlayer())
            builder.append(commandSource.getDisplayName().getString());
        else
            builder.append(initiator.getName());

        builder.append(" on: ");
        builder.append(Utilities.getDateTimeFormatter().format(LocalDateTime.now()));

        log.info(builder.toString());
    }
    @Override
    public Void call() throws Exception {
        Path outFile = Utilities.getBackupRootPath(Utilities.getLevelName(server)).resolve(getFileName());

        log.trace("Outfile is: {}", outFile);

        AtomicReference<Optional<WorldSavingState>> state = new AtomicReference<>(Optional.empty());

        try {
            Globals.INSTANCE.disableWatchdog = true;
            //I think I should synchronise these two next calls...

            // Run the world-save + auto-save-disable on the server thread, synchronously,
            // so that the file copy below never reads a half-flushed world.
            //
            // Normal backups: the server is running, so we submit the task and block
            //   until the main thread completes it.
            // Restore-time "Old_World" backups: the server thread is already dead
            //   (halt() already flushed the world to disk), so there is nothing to
            //   submit — we skip the save step and proceed straight to copying files.
            if (server.getRunningThread().isAlive()) {
                server.submit(() -> {
                    if (save) { //save the world
                        // We need to flush everything as next thing we'll be copying all the files.
                        // this is mostly the reason for #81 - minecraft doesn't flush during scheduled saves.
                        log.sendInfoAL(this.commandSource, "Saving server...");

                        server.saveAllChunks(true, true, false);
                    }
                    state.set(Optional.of(WorldSavingState.disable(server)));
                }).join();
            }

            Globals.INSTANCE.updateTMPFSFlag(server);

            log.sendInfoAL(this, "Starting backup");

            Path world = Utilities.getWorldFolder(server);

            log.trace("Minecraft world is: {}", world);

            Files.createDirectories(outFile.getParent());
            Files.createFile(outFile);

            int coreCount;

            if (config.get().compressionCoreCountLimit <= 0) coreCount = Runtime.getRuntime().availableProcessors();
            else
                coreCount = Math.min(config.get().compressionCoreCountLimit, Runtime.getRuntime().availableProcessors());

            log.trace("Running compression on {} threads. Available cores: {}", coreCount, Runtime.getRuntime().availableProcessors());

            switch (config.get().format) {
                case ZIP -> {
                    if (coreCount > 1 && !Globals.INSTANCE.disableTMPFS()) {
                        log.trace("Using PARALLEL Zip Compressor. Threads: {}", coreCount);
                        ParallelZipCompressor.getInstance().createArchive(world, outFile, this, coreCount);
                    } else {
                        log.trace("Using REGULAR Zip Compressor.");
                        ZipCompressor.getInstance().createArchive(world, outFile, this, coreCount);
                    }
                }
                case BZIP2 -> ParallelBZip2Compressor.getInstance().createArchive(world, outFile, this, coreCount);
                case GZIP -> ParallelGzipCompressor.getInstance().createArchive(world, outFile, this, coreCount);
                case TAR -> new AbstractTarArchiver().createArchive(world, outFile, this, coreCount);
            }

            if(cleanup) new Cleanup(commandSource, Utilities.getLevelName(server)).call();

            if (config.get().broadcastBackupDone) Utilities.notifyPlayers(server, "Done!");
            else log.sendInfoAL(this, "Done!");

        } catch (Throwable e) {
            //ExecutorService swallows exception, so I need to catch everything
            log.error("An exception occurred when trying to create a new backup file!", e);

            if (ConfigHelper.INSTANCE.get().integrityVerificationMode.isStrict()) {
                try {
                    Files.delete(outFile);
                } catch (IOException ex) {
                    log.error("An exception occurred while trying go delete: {}", outFile, ex);
                }
            }

            if (initiator == ActionInitiator.Player)
                log.sendError(this, "An exception occurred when trying to create new backup file!");

            throw e;
        } finally {
            if (state.get().isPresent()) {
                state.get().get().enable(server);
            }
            Globals.INSTANCE.disableWatchdog = false;
        }

        return null;
    }

    private String getFileName() {
        return Utilities.getDateTimeFormatter().format(startDate) +
                (comment != null ? "#" + comment.replaceAll("[\\\\/:*?\"<>|#]", "") : "") +
                config.get().format.getCompleteString();
    }
    public static class Builder {
        private MinecraftServer server;
        private CommandSourceStack commandSource;
        private ActionInitiator initiator;
        private boolean save;
        private boolean cleanup;
        private String comment;
        private boolean announce;

        private boolean guessInitiator;

        public Builder() {
            this.server = null;
            this.commandSource = null;
            this.initiator = null;
            this.save = false;
            cleanup = true; //defaults
            this.comment = null;
            this.announce = false;

            guessInitiator = false;
        }

        public static ExecutableBackup.Builder newBackupContextBuilder() {
            return new ExecutableBackup.Builder();
        }

        public ExecutableBackup.Builder setCommandSource(CommandSourceStack commandSource) {
            this.commandSource = commandSource;
            return this;
        }

        public ExecutableBackup.Builder setServer(MinecraftServer server) {
            this.server = server;
            return this;
        }

        public ExecutableBackup.Builder setInitiator(ActionInitiator initiator) {
            this.initiator = initiator;
            return this;
        }

        public ExecutableBackup.Builder setComment(String comment) {
            this.comment = comment;
            return this;
        }

        public ExecutableBackup.Builder guessInitiator() {
            this.guessInitiator = true;
            return this;
        }

        public ExecutableBackup.Builder saveServer() {
            this.save = true;
            return this;
        }

        public ExecutableBackup.Builder noCleanup() {
            this.cleanup = false;
            return this;
        }

        public ExecutableBackup.Builder announce() {
            this.announce = true;
            return this;
        }

        public ExecutableBackup build() {
            if (guessInitiator) {
                initiator = Utilities.wasSentByPlayer(commandSource) ? ActionInitiator.Player : ActionInitiator.ServerConsole;
            } else if (initiator == null) throw new NoSuchElementException("No initiator provided!");

            if (server == null) {
                if (commandSource != null) setServer(commandSource.getServer());
                else throw new RuntimeException("Neither MinecraftServer or CommandSourceStack were provided!");
            }

            ExecutableBackup v =  new ExecutableBackup(server, commandSource, initiator, save, cleanup, comment, LocalDateTime.now());

            if(announce) v.announce();

            return v;
        }
    }
}
