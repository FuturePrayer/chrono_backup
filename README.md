# ChronoBackup

ChronoBackup provides a way to automatically make a backup of your Minecraft world, compress it, and even restore it later, replacing your old world, all without leaving the game.

> **Derived work notice:** ChronoBackup is a fork and derivative of
> [Textile Backup](https://github.com/Szum123321/textile_backup) by Szum123321,
> licensed under the GNU General Public License v3. See `LICENSE` for details.

## What is it?
ChronoBackup provides a way to automatically make a backup of your world, zip it and even bring it back later, replacing your old world, all without leaving the game.

------------
### List of features
- Multithreaded compression: backups are made much faster than with other mods.
- Multiple compression formats: performance can be tuned to your preference
- It's super easy to bring back an old version of your world (Requires server restart)
- Built-in management features: you can whitelist/blacklist players' access to backup commands
- Automatic deletion of old files (Age-, Number- and Size- based)
- Highly configurable
- Fully server-sided: all features are available even if it's only present on the server

------------
This mod requires both the Fabric API and Cloth Config to run.

Feel free to use this mod in your modpack or on a server!

------------

## Upgrading from Textile Backup

ChronoBackup automatically migrates your existing Textile Backup configuration
(`config/textile_backup.json5`) to the new config name on first launch. Your
existing backups remain compatible — the archive integrity metadata format is
unchanged, so backups created by the original Textile Backup can still be
verified and restored.

------------

### Credits

- **Szum123321** — original author of [Textile Backup](https://github.com/Szum123321/textile_backup)
- Textile Backup contributors: 1a2s3d4f1, pm709, Harveykang, 66Leo66, IzzyBizzy45
