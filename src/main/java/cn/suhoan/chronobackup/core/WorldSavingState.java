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

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

import java.util.HashSet;
import java.util.Set;

public class WorldSavingState {
	private final Set<ResourceKey<Level>> data;

	private WorldSavingState(Set<ResourceKey<Level>> data) {
		this.data = data;
	}

	public static WorldSavingState disable(MinecraftServer server) {
		Set<ResourceKey<Level>> data = new HashSet<>();

		for (ServerLevel serverWorld : server.getAllLevels()) {
			if (serverWorld == null || serverWorld.noSave) continue;
			serverWorld.noSave = true;
			data.add(serverWorld.dimension());
		}
		return new WorldSavingState(data);
	}

	public void enable(MinecraftServer server) {
		for (ServerLevel serverWorld : server.getAllLevels()) {
			if (serverWorld != null && data.contains(serverWorld.dimension()))
				serverWorld.noSave = false;
		}
	}
}
