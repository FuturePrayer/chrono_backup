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

package cn.suhoan.chronobackup.core;

import net.minecraft.server.MinecraftServer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.minecraft.world.level.Level;
import cn.suhoan.chronobackup.ChronoBackup;
import cn.suhoan.chronobackup.ChronoLogger;
import cn.suhoan.chronobackup.config.ConfigHelper;
import cn.suhoan.chronobackup.mixin.MinecraftServerSessionAccessor;
import org.apache.commons.io.file.SimplePathVisitor;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.*;
import java.time.format.DateTimeFormatter;

public class Utilities {
	private final static ConfigHelper config = ConfigHelper.INSTANCE;
	private final static ChronoLogger log = new ChronoLogger(ChronoBackup.MOD_NAME);

	//I'm keeping this wrapper function for easier backporting
	public static boolean wasSentByPlayer(CommandSourceStack source) { return source.getEntity() instanceof net.minecraft.world.entity.player.Player; }

	public static void notifyPlayers(@NotNull MinecraftServer server, String msg) {
		MutableComponent message = log.getPrefixText();
		message.append(Component.literal(msg).withStyle(ChatFormatting.WHITE));

		server.getPlayerList().broadcastSystemMessage(message, false);
	}

	public static String getLevelName(MinecraftServer server) {
		return 	((MinecraftServerSessionAccessor)server).getStorageSource().getLevelId();
	}

	public static Path getWorldFolder(MinecraftServer server) {
		return ((MinecraftServerSessionAccessor)server)
				.getStorageSource()
				.getDimensionPath(Level.OVERWORLD);
	}

	public static void deleteDirectory(Path path) throws IOException {
		Files.walkFileTree(path, new SimplePathVisitor() {
			@Override
			public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
				Files.delete(file);
				return FileVisitResult.CONTINUE;
			}

			@Override
			public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
				Files.delete(dir);
				return FileVisitResult.CONTINUE;
			}
		});
	}

	public static void disableWorldSaving(MinecraftServer server) {
		for (ServerLevel serverWorld : server.getAllLevels()) {
			if (serverWorld != null && !serverWorld.noSave)
				serverWorld.noSave = true;
		}
	}

	public static void enableWorldSaving(MinecraftServer server) {
		for (ServerLevel serverWorld : server.getAllLevels()) {
			if (serverWorld != null && serverWorld.noSave)
				serverWorld.noSave = false;
		}
	}

	public static boolean isWindows() {
		return System.getProperty("os.name").toLowerCase().contains("win");
	}

	public static Path getBackupRootPath(String worldName) {
		Path path = Path.of(config.get().backupDirectoryPath).toAbsolutePath();

		if (config.get().perWorldBackup) path = path.resolve(worldName);

		if(Files.notExists(path)) {
			try {
				Files.createDirectories(path);
			} catch (IOException e) {
				//I REALLY shouldn't be handling this here
			}
		}

		return path;
	}

	// Pre-allocated constants so we don't reconstruct a Path on every file visit.
	private static final Path SESSION_LOCK = Path.of("session.lock");
	private static final Path STATUS_FILE = Path.of(CompressionStatus.DATA_FILENAME);

	public static boolean isBlacklisted(Path path) {
		Path fileName = path.getFileName();
		if (SESSION_LOCK.equals(fileName)) return true;
		if (STATUS_FILE.equals(fileName)) return true;

		List<String> blacklist = config.get().fileBlacklist;
		if (blacklist.isEmpty()) return false;

		// path::startsWith checks a path prefix (e.g. "logs" matches "logs/foo").
		for (String entry : blacklist) {
			if (path.startsWith(entry)) return true;
		}
		return false;
	}

	public static DateTimeFormatter getDateTimeFormatter() {
		return DateTimeFormatter.ofPattern(config.get().dateTimeFormat);
	}

	public static String formatDuration(Duration duration) {
		DateTimeFormatter formatter;

		if(duration.toHours() > 0) formatter = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");
		else if(duration.toMinutes() > 0) formatter = DateTimeFormatter.ofPattern("mm:ss.SSS");
		else formatter = DateTimeFormatter.ofPattern("ss.SSS");

		return LocalTime.ofNanoOfDay(duration.toNanos()).format(formatter);
	}
}
