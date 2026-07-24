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

package cn.suhoan.chronobackup.core.restore;

import cn.suhoan.chronobackup.Globals;
import cn.suhoan.chronobackup.ChronoBackup;
import cn.suhoan.chronobackup.ChronoLogger;
import cn.suhoan.chronobackup.config.ConfigHelper;
import cn.suhoan.chronobackup.config.ConfigPOJO;
import cn.suhoan.chronobackup.core.ActionInitiator;
import cn.suhoan.chronobackup.core.CompressionStatus;
import cn.suhoan.chronobackup.core.Utilities;
import cn.suhoan.chronobackup.core.create.ExecutableBackup;
import cn.suhoan.chronobackup.core.restore.decompressors.GenericTarDecompressor;
import cn.suhoan.chronobackup.core.restore.decompressors.ZipDecompressor;
import cn.suhoan.chronobackup.mixin.MinecraftServerSessionAccessor;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.FutureTask;

/**
 * This class restores a file provided by RestoreContext.
 */
public class RestoreBackupRunnable implements Runnable {
    private final static ChronoLogger log = new ChronoLogger(ChronoBackup.MOD_NAME);
    private final static ConfigHelper config = ConfigHelper.INSTANCE;

    private final RestoreContext ctx;

    public RestoreBackupRunnable(RestoreContext ctx) {
        this.ctx = ctx;
    }

    @Override
    public void run() {
        Globals.INSTANCE.globalShutdownBackupFlag.set(false);

        log.info("Shutting down server...");

        ctx.server().halt(false);

        Path worldFile = Utilities.getWorldFolder(ctx.server()),
                tmp;

        try {
            tmp = Files.createTempDirectory(
                    ctx.server().getServerDirectory().toAbsolutePath(),
                    ctx.restoreableFile().getFile().getFileName().toString()
            );
        } catch (IOException e) {
            log.error("An exception occurred while unpacking backup", e);
            return;
        }

        //By making a separate thread we can start unpacking an old backup instantly
        //Let the server shut down gracefully, and wait for the old world backup to complete
        FutureTask<Void> waitForShutdown = new FutureTask<>(() -> {
            ctx.server().getRunningThread().join(); //wait for server thread to die and save all its state

            if(config.get().backupOldWorlds) {
                return ExecutableBackup.Builder
                                .newBackupContextBuilder()
                                .setServer(ctx.server())
                                .setInitiator(ActionInitiator.Restore)
                                .noCleanup()
                                .setComment("Old_World" + (ctx.comment() != null ? "_" + ctx.comment() : ""))
                                .announce()
                                .build().call();
            }
            return null;
        });

        //run the thread.
        new Thread(waitForShutdown, "Server shutdown wait thread").start();

        try {
            log.info("Starting decompression...");

            long hash;

            if (ctx.restoreableFile().getArchiveFormat() == ConfigPOJO.ArchiveFormat.ZIP)
                hash = ZipDecompressor.decompress(ctx.restoreableFile().getFile(), tmp);
            else
                hash = GenericTarDecompressor.decompress(ctx.restoreableFile().getFile(), tmp);

            log.info("Waiting for server to fully terminate...");

            //locks until the backup is finished and the server is dead
            waitForShutdown.get();

            Optional<String> errorMsg;

            if(Files.notExists(CompressionStatus.resolveStatusFilename(tmp))) {
                errorMsg = Optional.of("Status file not found!");
            } else {
                CompressionStatus status = CompressionStatus.readFromFile(tmp);

                log.info("Status: {}", status);

                Files.delete(tmp.resolve(CompressionStatus.DATA_FILENAME));

                errorMsg = status.validate(hash, ctx);
            }

            if(errorMsg.isEmpty() || !config.get().integrityVerificationMode.verify()) {
                if (errorMsg.isEmpty()) log.info("Backup valid. Restoring");
                else log.info("Backup is damaged, but verification is disabled [{}]. Restoring", errorMsg.get());

                //Disables write lock to override world file
                ((MinecraftServerSessionAccessor) ctx.server()).getStorageSource().close();

                Utilities.deleteDirectory(worldFile);
                Files.move(tmp, worldFile);

                if (config.get().deleteOldBackupAfterRestore) {
                    log.info("Deleting restored backup file");
                    Files.delete(ctx.restoreableFile().getFile());
                }
            } else {
                log.error(errorMsg.get());
            }

        } catch (Exception e) {
            log.error("An exception occurred while trying to restore a backup!", e);
        } finally {
            //Regardless of what happened, we should still clean up
            if(Files.exists(tmp)) {
                try {
                    Utilities.deleteDirectory(tmp);
                } catch (IOException ignored) {}
            }
        }

        //in case we're playing on client
        Globals.INSTANCE.globalShutdownBackupFlag.set(true);

        log.info("Done!");
    }
}