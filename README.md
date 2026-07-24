# ChronoBackup

> **声明：** ChronoBackup 是 [Textile Backup](https://github.com/Szum123321/textile_backup)（作者 Szum123321）的 fork 与衍生作品，基于 GPL v3 协议开源。原项目的版权声明与许可证见 `LICENSE` 文件。

ChronoBackup 是一个面向 Fabric 的 Minecraft 世界备份模组。它能够自动定时备份整个世界、压缩归档，并能在不离开游戏的情况下恢复到任意历史版本。本模组完全运行在服务端，客户端无需安装即可使用全部功能。

---

## 功能特性

- **多线程压缩**：备份时使用并行 deflate/gzip/bzip2，速度远快于同类模组
- **多种压缩格式**：支持 ZIP / GZIP（tar.gz）/ BZIP2（tar.bz2）/ TAR，可按需调优
- **一键恢复旧世界**：在游戏内即可恢复到任意历史版本（需要服务器重启一次以替换世界文件）
- **完整性校验**：备份时计算文件树哈希，恢复时重新校验，防止备份损坏
- **自动清理旧备份**：按 年龄 / 数量 / 总大小 三种策略自动删除过期备份
- **权限管理**：内置玩家白名单/黑名单，精细控制谁能使用备份命令
- **完全服务端化**：只装在服务端即拥有全部功能，客户端无感

---

## 安装

### 前置模组

ChronoBackup 依赖以下模组才能运行：

| 模组 | 说明 |
|------|------|
| [Fabric API](https://modrinth.com/mod/fabric-api) | **必需**。Fabric 模组的基础 API 库 |
| [Cloth Config](https://modrinth.com/mod/cloth-config) | **必需**。配置界面库，用于游戏内修改配置 |
| [Mod Menu](https://modrinth.com/mod/modmenu) | 可选。安装后可在游戏内通过 Mod 菜单可视化编辑配置 |

### 模组放哪里

1. 将 ChronoBackup 的 `.jar` 文件放入**服务端**的 `mods/` 文件夹中
2. 同样将 Fabric API 与 Cloth Config 的 `.jar` 放入 `mods/` 文件夹
3. 重启服务器即可生效

> 由于本模组完全服务端化，**客户端无需安装** ChronoBackup。如果你在单人整合包中使用，则客户端（即服务端）需要安装。

### 环境要求

- Minecraft **26.2**（Chaos Cubed）或更高
- Fabric Loader **0.19.3** 或更高
- Java **25** 或更高

---

## 使用方法

所有功能通过 `/backup` 命令访问。默认情况下，只有 OP 等级达到配置中 `permissionLevel`（默认 4，即服务器管理员）的玩家，或被加入白名单的玩家才能使用。

### 命令一览

| 命令 | 说明 |
|------|------|
| `/backup start [注释]` | 立即启动一次备份，可附带注释（会写进备份文件名） |
| `/backup list` | 列出所有可用的备份文件 |
| `/backup restore <文件名\|latest> [注释]` | 恢复到指定备份（或最近一次备份），执行前有 30 秒倒计时 |
| `/backup killR` | 取消正在进行的恢复倒计时 |
| `/backup delete <文件名>` | 删除指定的备份文件 |
| `/backup cleanup` | 立即执行一次旧备份清理 |
| `/backup whitelist add\|remove\|list [玩家]` | 管理备份命令白名单 |
| `/backup blacklist add\|remove\|list [玩家]` | 管理备份命令黑名单 |

### 备份触发方式

ChronoBackup 提供四种备份触发方式：

1. **定时备份**：按配置的 `backupInterval`（默认 3600 秒）自动备份。当服务器无玩家时默认不备份（可通过 `doBackupsOnEmptyServer` 开启）
2. **手动备份**：通过 `/backup start` 命令触发
3. **关服备份**：服务器关闭时自动备份一次（可通过 `shutdownBackup` 关闭）
4. **恢复前备份**：恢复世界前，可选对当前世界做一次备份（`backupOldWorlds`）

### 备份存放位置

- 默认存放在服务器运行目录下的 `backup/` 文件夹
- 若开启 `perWorldBackup`（默认开启），则按世界名分子目录：`backup/<世界名>/`
- 备份文件名格式：`<日期时间>#<注释>.<扩展名>`，例如 `2026.07.24_15-30-00#每周备份.zip`

### 配置文件

配置文件位于 `config/chronobackup.json5`，可直接用文本编辑器修改，也可在安装了 Mod Menu 的情况下从游戏内可视化编辑。主要配置项：

| 配置项 | 默认值 | 说明 |
|--------|--------|------|
| `backupInterval` | 3600 | 自动备份间隔（秒），0 禁用定时备份 |
| `format` | ZIP | 压缩格式（ZIP/GZIP/BZIP2/TAR） |
| `compression` | 7 | ZIP 压缩级别（0-9） |
| `compressionCoreCountLimit` | 0 | 压缩用 CPU 核心数，0 表示全部 |
| `backupsToKeep` | 10 | 保留的最大备份数，0 不限 |
| `maxAge` | 0 | 备份最大年龄（秒），0 不限 |
| `maxSize` | 0 | 备份文件夹最大尺寸（KiB），0 不限 |
| `restoreDelay` | 30 | 恢复前倒计时（秒） |
| `backupDirectoryPath` | backup/ | 备份存放路径 |
| `permissionLevel` | 4 | 使用命令所需 OP 等级 |

---

## 版本对照表

| ChronoBackup 版本 | Minecraft 版本 | Fabric Loader | 说明 |
|-------------------|----------------|----------------|------|
| 1.0-alpha1 | 26.2 | 0.19.3+ | 首个 alpha 版本，基于 Textile Backup 3.1.3 改名迁移 |

> 后续版本对照表会随发布更新。本表对应的是开发分支的最新状态，实际可用版本以发布页为准。

---

## 如何开发

### 构建环境要求

| 组件 | 版本 |
|------|------|
| JDK | 25（运行 Gradle 的 JVM 可用 25 或 26） |
| Gradle | 9.6.1（仓库 wrapper 已配置腾讯镜像加速下载） |
| Fabric Loom | 1.17-SNAPSHOT |

### 从源码构建

```bash
# 克隆仓库
git clone https://github.com/FuturePrayer/chrono_backup.git
cd chrono_backup

# 切换到对应分支
git checkout feature/upgrade-26.2

# 构建（首次会自动通过腾讯镜像下载 Gradle 9.6.1 及依赖）
./gradlew build

# 构建产物位于 build/libs/chronobackup-<版本>.jar
```

### 开发调试

```bash
# 生成 MC 反编译源码（用于查阅 Mojang 官方 mappings）
./gradlew genSources

# 启动开发服务器（用于运行时测试）
./gradlew runServer
```

### 关于 Mojang Mappings

Minecraft 26.x 起官方发布未混淆的代码，Fabric Loom 1.17 默认使用 **Mojang 官方 mappings**（而非 Yarn）。本项目的 `gradle.properties` 中设置了 `fabric.loom.disableObfuscation=true`，表示 MC jar 自带 mappings，无需额外声明 mappings 依赖。开发时引用的 Minecraft 类名均为 Mojang 命名（如 `CommandSourceStack`、`ServerLevel`、`Component` 等），而非 Yarn 命名。

### 项目结构

```
src/main/java/cn/suhoan/chronobackup/
├── ChronoBackup.java          # 模组入口
├── ChronoLogger.java          # 日志器
├── Globals.java               # 全局状态、线程池
├── client/                     # 客户端（ModMenu 集成）
├── commands/                   # 命令系统
│   ├── create/                 #   备份/清理命令
│   ├── manage/                 #   列表/删除/白黑名单
│   └── restore/                #   恢复/取消恢复
├── config/                     # 配置（Cloth Config + AutoConfig）
├── core/
│   ├── create/                 #   备份执行体、压缩器
│   │   └── compressors/        #     ZIP/GZIP/BZIP2/TAR 压缩器
│   ├── restore/                #   恢复流程、解压器
│   ├── digest/                 #   完整性哈希（自研 BalticHash）
│   └── ...
└── mixin/                      # Mixin（看门狗抑制、Session 访问器）
```

---

## 许可证

本项目基于 **GNU General Public License v3**（或更新版本）开源。

- 原项目 Textile Backup 的版权归属 Szum123321（Copyright (C) 2022）
- ChronoBackup 的修改版权归属 suhoan（Modifications Copyright (C) 2026）
- 打包进 jar 的第三方库（Apache Commons Compress、XZ、parallelgzip、AT4J 并行 bzip2）的许可证声明见 `Copyright_Notice`

## 致谢

- **Szum123321** — 原项目 [Textile Backup](https://github.com/Szum123321/textile_backup) 的作者
- Textile Backup 的贡献者：1a2s3d4f1、pm709、Harveykang、66Leo66、IzzyBizzy45
