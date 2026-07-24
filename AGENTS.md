# AGENTS.md

本文件为 AI 编程智能体（如 ZCode）提供本项目的关键上下文，使其能高效、正确地协助开发。

## 项目概述

**ChronoBackup** 是一个面向 Fabric 的 Minecraft 世界备份模组，是 [Textile Backup](https://github.com/Szum123321/textile_backup)（作者 Szum123321）的 fork 与衍生作品，基于 GPL v3 开源。

功能：自动定时备份世界、多线程压缩归档、游戏内一键恢复旧世界、完整性校验、自动清理旧备份、白/黑名单权限管理。完全服务端化。

## 技术栈与版本（务必遵守）

所有版本号以 `gradle.properties` 为权威来源，修改版本时改那里，不要散落各处。

| 组件 | 值（见 gradle.properties） |
|------|--------------------------|
| Minecraft | `minecraft_version`（当前 26.2） |
| Fabric Loader | `loader_version`（当前 0.19.3） |
| Fabric API | `fabric_version`（当前 0.155.2+26.2） |
| Cloth Config | `cloth_version`（当前 26.2.155） |
| ModMenu | `modmenu_version`（当前 20.0.1） |
| Mod 版本 | `mod_version`（当前 1.0-alpha1） |
| JDK | 25（`options.release = 25`；宿主 JDK 可为 25 或 26） |
| Gradle | 9.6.1（wrapper，腾讯镜像） |
| Fabric Loom | 1.17-SNAPSHOT |

## 构建与开发

```bash
# 构建（产物：build/libs/chronobackup-<mod_version>.jar）
./gradlew build

# 仅编译检查
./gradlew compileJava

# 生成 MC 反编译源码（查阅 Mojang mappings 时用）
./gradlew genSources

# 启动开发服务器（运行时测试备份/恢复流程）
./gradlew runServer
```

构建环境要求：宿主 JDK 25 或 26（Gradle 通过 `options.release = 25` 交叉编译目标）。无需单独安装 JDK 25——用 JDK 26 运行 Gradle 即可。

## 关键架构知识（修改前必读）

### Mojang Mappings（不是 Yarn）

MC 26.x 起官方发布未混淆代码，本项目使用 **Mojang 官方 mappings**（非 Yarn）。`gradle.properties` 中的 `fabric.loom.disableObfuscation=true` 让 Loom 跳过去混淆步骤——MC jar 自带 mappings，无需声明 yarn_mappings。代码中引用的 MC 类名均为 Mojang 命名（如 `CommandSourceStack`、`ServerLevel`、`Component`、`MinecraftServer.storageSource`）。

核实 MC API 时：`./gradlew genSources` 后查看 `.gradle/loom-cache/` 下的反编译源码，或用 `javap -cp <minecraft-merged.jar> <全限定类名>` 读签名。**不要凭记忆用 Yarn 名**。

### 构建配置的特殊点（26.x + Loom 1.17）

- `disable-obfuscation` 模式下 `modImplementation` 等配置不可用，依赖用 `implementation`/`api`
- `publishing` 块不能用 `remapJar`（该模式下无此 task），改用 `jar`
- Gradle 9 移除了顶层 `sourceCompatibility`/`archivesBaseName`，改用 `java {}` 块和 `base { archivesName = ... }`
- `.properties` 文件**不支持行内注释**（`key=value # 注释` 会把 `#` 后内容并进值）

### 核心数据流

**备份**：触发源（Timer/Command/Shutdown）→ `ExecutableBackup.call()` → 主线程同步 `submit().join()` 保存世界 + 禁用自动保存 → 后台线程选压缩器（ZIP/GZIP/BZIP2/TAR）→ `AbstractCompressor.createArchive` 遍历世界目录、边读边算 BalticHash、并行压缩 → 追加 `textile_status.data` 元数据 → Cleanup 清理旧备份。

**恢复**：`/backup restore` → AwaitThread 倒计时 → `RestoreBackupRunnable` → `server.halt()` 关服（自动保存世界）→ 等待线程死亡 + 可选 Old_World 备份（此时跳过 saveAll，因世界已保存）→ 解压校验 hash → 替换世界文件。

### Mixin（仅 2 个，修改需极度谨慎）

- `MinecraftServerSessionAccessor`：`@Accessor("storageSource")` 访问 `MinecraftServer` 的世界存储
- `DedicatedServerWatchdogMixin`：`@ModifyVariable` 备份期间麻痹看门狗（target `Util.getNanos()`，靠 `ordinal` 匹配）

Mixin 失败会直接崩游戏。修改后务必 `runServer` 实测。

### 权限系统（26.2 新 API）

26.2 重构了权限系统：`CommandSourceStack` 不再有 `hasPermissionLevel(int)`。本项目用：
```java
ctx.permissions().hasPermission(new Permission.HasCommandLevel(PermissionLevel.byId(n)))
```

### 哈希等价性约束（硬约束）

`BalticHash`（自研 SeaHash 变体）的输出值是备份完整性校验的根基。**任何对 BalticHash 的优化/重构必须保证相同输入产生相同输出**，否则无法校验旧备份。改动后用等价性测试验证（对比原实现，多种数据长度 × 分块方式）。

## 项目结构

```
src/main/java/cn/suhoan/chronobackup/
├── ChronoBackup.java          # 模组入口、命令注册、配置迁移
├── ChronoLogger.java          # 日志器
├── Globals.java               # 全局状态、单线程备份队列、TMPFS 检查
├── client/ModMenuEntry.java   # ModMenu 集成（AutoConfigClient）
├── commands/                  # /backup 命令系统（create/manage/restore）
├── config/                    # 配置（Cloth Config + AutoConfig）
├── core/
│   ├── create/                # 备份执行体、压缩器
│   │   ├── ExecutableBackup.java   # 备份核心 Callable
│   │   └── compressors/            # ZIP(串行+并行)/GZIP/BZIP2/TAR
│   ├── restore/               # 恢复流程、解压器
│   ├── digest/                # BalticHash + FileTreeHashBuilder（无锁聚合）
│   ├── CompressionStatus.java # 归档元数据（Java 序列化）
│   └── Utilities.java         # 世界路径、黑名单、广播
└── mixin/                     # 2 个 Mixin
```

## 开发规范

- **版权头**：每个 Java 文件保留原 `Copyright (C) 2022 Szum123321` + 追加 `Modifications Copyright (C) 2026 suhoan`（GPL 合规）
- **提交**：commit message 用英文，首行简述，正文说明 what/why。中文讨论可，但 commit 保留英文
- **分支**：`master` 是主干。大改动开 feature 分支，再合并
- **品牌**：mod id=`chronobackup`，包名 `cn.suhoan.chronobackup`。不要复用原项目 `textile_backup` 标识（GPL 合规已处理，详见 README 声明）
- **`textile_status.data`**：归档内元数据文件名**故意保留原名**（向后兼容旧版 Textile Backup 生成的备份），不要改

## 发布流程

发布通过 GitHub Actions 自动化，详见 `.github/workflows/release.yml`。

**触发方式**：推送与 `gradle.properties` 中 `mod_version` 同名的 git tag（如 `1.0-alpha1`）。

工作流自动：构建 jar → 创建 GitHub Release（tag 名为版本号）→ 上传 jar → 生成含游戏版本与前置 mod 版本要求的 release notes。

### 如果自动 release notes 失败（智能体用 gh 命令补写）

若工作流上传了 jar 但 release 说明为空或不正确，用以下命令补写（版本号替换为实际值）：

```bash
# 1. 等待 tag 对应的工作流运行完成
gh run list --workflow=release.yml --limit 1
gh run watch <run-id>

# 2. 读取版本号
MOD_VERSION=$(grep '^mod_version' gradle.properties | sed 's/.*= *//')
MC_VERSION=$(grep '^minecraft_version' gradle.properties | sed 's/.*= *//')
LOADER=$(grep '^loader_version' gradle.properties | sed 's/.*= *//')
FABRIC_API=$(grep '^fabric_version' gradle.properties | sed 's/.*= *//')
CLOTH=$(grep '^cloth_version' gradle.properties | sed 's/.*= *//')
MODMENU=$(grep '^modmenu_version' gradle.properties | sed 's/.*= *//')

# 3. 写入 release 说明
gh release edit "$MOD_VERSION" --notes ""
gh release edit "$MOD_VERSION" --notes-file - <<EOF
## ChronoBackup $MOD_VERSION

**适用游戏版本：** Minecraft $MC_VERSION

**前置模组要求：**
- Fabric Loader >= $LOADER
- Fabric API $FABRIC_API（必需）
- Cloth Config $CLOTH（必需）
- ModMenu $MODMENU（可选）

**运行环境：** Java 25+

将 ChronoBackup-$MOD_VERSION.jar 放入服务端 mods/ 文件夹即可。
EOF
```
