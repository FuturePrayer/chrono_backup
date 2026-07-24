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

import net.minecraft.registry.RegistryKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.World;

import java.util.HashSet;
import java.util.Set;

public class WorldSavingState {
	private final Set<RegistryKey<World>> data;

	private WorldSavingState(Set<RegistryKey<World>> data) {
		this.data = data;
	}

	public static WorldSavingState disable(MinecraftServer server) {
		Set<RegistryKey<World>> data = new HashSet<>();

		for (ServerWorld serverWorld : server.getWorlds()) {
			if (serverWorld == null || serverWorld.savingDisabled) continue;
			serverWorld.savingDisabled = true;
			data.add(serverWorld.getRegistryKey());
		}
		return new WorldSavingState(data);
	}

	public void enable(MinecraftServer server) {
		for (ServerWorld serverWorld : server.getWorlds()) {
			if (serverWorld != null && data.contains(serverWorld.getRegistryKey()))
				serverWorld.savingDisabled = false;
		}
	}
}
