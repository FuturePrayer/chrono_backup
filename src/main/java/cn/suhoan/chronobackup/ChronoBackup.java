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

package cn.suhoan.chronobackup;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import me.shedaniel.autoconfig.AutoConfig;
import me.shedaniel.autoconfig.serializer.JanksonConfigSerializer;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.PermissionLevel;
import java.nio.file.Files;
import java.nio.file.Path;
import cn.suhoan.chronobackup.commands.create.CleanupCommand;
import cn.suhoan.chronobackup.commands.create.StartBackupCommand;
import cn.suhoan.chronobackup.commands.manage.BlacklistCommand;
import cn.suhoan.chronobackup.commands.manage.DeleteCommand;
import cn.suhoan.chronobackup.commands.manage.WhitelistCommand;
import cn.suhoan.chronobackup.commands.restore.KillRestoreCommand;
import cn.suhoan.chronobackup.commands.manage.ListBackupsCommand;
import cn.suhoan.chronobackup.commands.restore.RestoreBackupCommand;
import cn.suhoan.chronobackup.config.ConfigHelper;
import cn.suhoan.chronobackup.config.ConfigPOJO;
import cn.suhoan.chronobackup.core.ActionInitiator;
import cn.suhoan.chronobackup.core.create.BackupScheduler;
import cn.suhoan.chronobackup.core.create.ExecutableBackup;

public class ChronoBackup implements ModInitializer {
    public static final String MOD_NAME = "ChronoBackup";
    public static final String MOD_ID = "chronobackup";

    private final static ChronoLogger log = new ChronoLogger(MOD_NAME);
    private final static ConfigHelper config = ConfigHelper.INSTANCE;

    @Override
    public void onInitialize() {
        Globals.INSTANCE.setCombinedVersionString(
                FabricLoader.getInstance().getModContainer(MOD_ID).orElseThrow().getMetadata().getVersion().getFriendlyString() +
                        ":" +
                        FabricLoader.getInstance().getModContainer("minecraft").orElseThrow().getMetadata().getVersion().getFriendlyString()
        );

        log.info("Starting ChronoBackup {}", Globals.INSTANCE.getCombinedVersionString());

        migrateLegacyConfig();

        ConfigHelper.updateInstance(AutoConfig.register(ConfigPOJO.class, JanksonConfigSerializer::new));

        ServerTickEvents.END_SERVER_TICK.register(BackupScheduler::tick);

        //Restart Executor Service in single-player
        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            Globals.INSTANCE.resetQueueExecutor();
            Globals.INSTANCE.updateTMPFSFlag(server);
        });

        //Wait 60s for already submitted backups to finish. After that kill the bastards and run the one last if required
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            Globals.INSTANCE.shutdownQueueExecutor(60000);

            if (config.get().shutdownBackup && Globals.INSTANCE.globalShutdownBackupFlag.get()) {
                try {
                            ExecutableBackup.Builder
                                    .newBackupContextBuilder()
                                    .setServer(server)
                                    .setInitiator(ActionInitiator.Shutdown)
                                    .setComment("shutdown")
                                    .announce()
                                    .build()
                    .call();
                } catch (Exception ignored) {}
            }
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(
                LiteralArgumentBuilder.<CommandSourceStack>literal("backup")
                        .requires((ctx) -> {
                                    try {
                                        return ((config.get().playerWhitelist.contains(ctx.getEntityOrException().getScoreboardName()) ||
                                                ctx.permissions().hasPermission(new Permission.HasCommandLevel(PermissionLevel.byId(config.get().permissionLevel)))) &&
                                                !config.get().playerBlacklist.contains(ctx.getEntityOrException().getScoreboardName())) ||
                                                (ctx.getServer().isSingleplayer() &&
                                                        config.get().alwaysSingleplayerAllowed);
                                    } catch (Exception ignored) { //Command was called from server console.
                                        return true;
                                    }
                                }
                        )
                        .then(StartBackupCommand.register())
                        .then(CleanupCommand.register())
                        .then(WhitelistCommand.register())
                        .then(BlacklistCommand.register())
                        .then(RestoreBackupCommand.register())
                        .then(ListBackupsCommand.register())
                        .then(DeleteCommand.register())
                        .then(KillRestoreCommand.register())
        ));
    }

    /**
     * Migrates the legacy "textile_backup.json5" config (from the original Textile Backup mod)
     * to the new "chronobackup.json5" so existing users keep their settings after upgrading.
     * Only runs when the new config is absent and the legacy one is present.
     */
    private static void migrateLegacyConfig() {
        Path configDir = FabricLoader.getInstance().getConfigDir();
        Path newConfig = configDir.resolve(MOD_ID + ".json5");
        Path legacyConfig = configDir.resolve("textile_backup.json5");

        if (!Files.exists(newConfig) && Files.exists(legacyConfig)) {
            try {
                Files.copy(legacyConfig, newConfig);
                log.info("Migrated legacy configuration from {} to {}", legacyConfig.getFileName(), newConfig.getFileName());
            } catch (Exception e) {
                log.warn("Failed to migrate legacy configuration: {}", e.getMessage());
            }
        }
    }
}
