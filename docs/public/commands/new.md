# `keel new`

`keel new` 用 CLI 内置模板创建 Keel 多模块工程。目标目录必须不存在或为空。命令只创建文件，不解析 Gradle 依赖，也不执行编译。

## 获取 CLI

准备 JDK 17，设置 `JAVA_HOME`。无需把 Keel 加入 PATH，也无需先创建或构建业务工程。

在 [Keel Releases](https://github.com/LDmoxeii/keel/releases) 查看目标版本。若有 CLI 发行包，完整解压并保留同级的 `bin/` 和 `lib/`，在解压根目录从下方设置 `cli` 的一行开始，将脚本路径改为 PowerShell 的 `.\bin\keel.bat` 或 Unix 的 `./bin/keel`。GitHub 自动生成的 Source code 不是可执行发行包。

若没有 CLI 包，从 [Keel 源码](https://github.com/LDmoxeii/keel) 检出所需版本，在 **Keel 仓库根目录**运行以下一组命令。`installDist` 只需为目标版本构建一次 CLI；已有对应发行目录可跳过首行。示例在当前目录创建 `shop-api`，也可把它换成业务目录的绝对路径。

### Windows PowerShell

```powershell
.\gradlew.bat :tooling:keel-cli:installDist
$cli = '.\tooling\keel-cli\build\install\keel\bin\keel.bat'
& $cli --version
& $cli new --help
& $cli new --project shop-api
```

### Unix

```sh
sh ./gradlew :tooling:keel-cli:installDist
cli=./tooling/keel-cli/build/install/keel/bin/keel
"$cli" --version
"$cli" new -h
"$cli" new --project shop-api
```

## 用法

```text
keel new --project <dir> [--group <group>] [--artifact <artifact>] [--package <package>] [--name <name>]
```

| 参数 | 用途与默认值 | 示例的结果 |
|---|---|---|
| `--project` | 必填，指定不存在或已存在但为空的目录。 | `shop-api` |
| `--artifact` | Gradle 根工程名和启动类名的派生依据。默认把目录名转小写，连续非英文字母数字替换为一个连字符，去掉首尾连字符。须为字母开头的小写 kebab-case。 | `shop-api` |
| `--group` | Maven 组，使用小写点分形式。默认在 artifact 前加 `com.`，将连字符换成下划线，遇 Kotlin 关键字追加 `_app`。 | `com.shop_api` |
| `--package` | Kotlin 基包。默认从最终 group 逐段转换连字符和关键字，不再追加 artifact。显式值各段须以小写字母开头，只含小写字母、数字、下划线，不能是 Kotlin 关键字。 | `com.shop_api` |
| `--name` | 写入共享模型的项目名，默认等于最终 artifact，不改变 Gradle 工程名。 | `shop-api` |

例如 `keel new --project shop-api --group org.example --name "Shop API"` 的基包是 `org.example`。参数不可重复。单独执行 `keel new --help` 或 `keel new -h` 只向标准输出打印帮助，不需要目标目录，也不写文件。

## 布局与业务版本

生成内容包括 `settings.gradle.kts`、根 `build.gradle.kts`、Gradle wrapper、`contract`、`domain`、`application`、`adapter`、`start` 五个模块、`keel.yaml` 与 `model/_shared.model.yaml`。生成的配置使用 `model.dir: model` 和 `regeneration.lockFile: keel.lock`，不再声明 `sources`。

五模块布局固定。`keel.yaml` 的 `project.layout` 和 `modules` 描述工程结构，修改它们不会移动源码、改写 Gradle 模块或生成单模块工程。

业务工程版本统一在根 `build.gradle.kts` 的 `allprojects { version = "0.1.0-SNAPSHOT" }` 中设置。它不是 `--version` 打印的 CLI 版本，也不是 `new` 参数。

## 检查生成的工程

`gradle/libs.versions.toml` 的 `[versions].keel` 来自 CLI 构建版本，供插件和运行时共用。使用正式制品时，请选用对应发布版本的 CLI，确认该版本的插件标记和依赖已在 Maven Central 发布。`installDist` 只构建本地发行目录，不会发布制品。若当前源码是未发布版本，可运行[源码示例](../../../generator/examples/first-web-jpa/check.ps1)验证本地候选，不要把示例的临时仓库配置复制到业务工程。

依赖可用后，进入 `shop-api`，运行 `.\gradlew.bat keelPlan`（Unix：`sh ./gradlew keelPlan`），查看[生成计划](../reference/plan-json.md) `build/keel/plan.json`。初始模型尚未定义业务元素，`outcome` 为 `SUCCEEDED` 且 `items` 为空是正常结果。这一步不写业务源码。首次更新前按[命令行操作](index.md)保存 Git 基线。

## 退出码

| 码 | 含义 |
|---:|---|
| `0` | 工程创建成功或输出帮助 |
| `1` | 内部错误 |
| `2` | 参数错误或目标目录非空 |
| `3` | 不适用 |
| `4` | 当前启动位置不是发行版 |
| `5` | 不适用 |

`keel new` 只从发行版 `bin/keel` 启动；从 classes 目录直接运行会返回 `4`，并提示期望版本。
