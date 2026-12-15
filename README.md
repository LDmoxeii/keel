# Keel

[![CI](https://github.com/LDmoxeii/keel/actions/workflows/ci.yml/badge.svg)](https://github.com/LDmoxeii/keel/actions/workflows/ci.yml)
[![Maven Central](https://img.shields.io/maven-central/v/io.github.ldmoxeii/keel-runtime-core)](https://central.sonatype.com/artifact/io.github.ldmoxeii/keel-runtime-core)
[![GitHub Release](https://img.shields.io/github/v/release/LDmoxeii/keel)](https://github.com/LDmoxeii/keel/releases)
[![GitHub license](https://img.shields.io/badge/license-MIT-blue.svg)](https://github.com/LDmoxeii/keel/blob/master/LICENSE)
[![Ask DeepWiki](https://deepwiki.com/badge.svg)](https://deepwiki.com/LDmoxeii/keel)

Keel 是面向人机协作的工程开发框架。以 Kotlin/JVM、Spring Web、DDD 与 Clean Architecture 为当前实践，让已有业务工程在多轮模型变更中保留手写逻辑，暴露冲突，并能核验实现。

## 看一次已有工程的变更

在 Keel 仓库根目录用 PowerShell 7 执行，需 JDK 17、Git 和 Gradle Wrapper 所需依赖：

```powershell
./generator/examples/first-web-jpa/check.ps1
```

[这个示例](generator/examples/first-web-jpa/check.ps1)从当前源码构建 CLI 和本地候选制品，用 `keel new` 在 `build/first-web-jpa/<随机目录>/first-slice/` 创建独立工程。脚本把商品编码的长度上限从 64 改为 65，再次生成源码并运行真实 HTTP 请求。它不需要相邻仓库，也不验证从 Maven Central 下载正式制品的流程。

- **改设计**：编辑[模型中的商品字段](generator/examples/first-web-jpa/catalog.model.yaml)。未更新时，证据应显示 `model-drift`，锁定的生成基线仍不变。
- **更新源码**：`keel update` 合并已有实现。实体与工厂列入受管路径，手写扩展仍由项目维护。成功后模型摘要与锁定摘要一致。
- **核验行为**：`keel verify` 比对受管声明。[业务测试](generator/examples/first-web-jpa/FirstSliceTest.kt)再检查 `POST /catalog/items` 返回 200，数据库中的编码为 `created:probe`，证明手写回调仍然生效。

## 在自己的项目中使用

用 [`keel new`](docs/public/commands/new.md) 创建工程。把聚合、操作、入口和事件写入[模型切片](docs/public/reference/model-input.md)，业务判断写在代码里。更新前先看[源码归属](docs/public/reference/outputs.md)，更新后分别检查结构和项目测试。

[按任务查阅](docs/public/index.md) · [命令行操作](docs/public/commands/index.md) · [English](README.en.md)

## Gradle 入口

`keel new` 已在根构建脚本应用插件 `io.github.ldmoxeii.keel.pipeline`。插件与 CLI 共用项目根目录的 `keel.yaml`。使用正式制品时，先核对生成的 `gradle/libs.versions.toml` 中的 Keel 版本是否已发布；源码构建的 CLI 可能写入开发版本。

<!-- CAPABILITY_CONTRACT:PUBLIC_TASKS -->
常用任务：

- `keelAgentSnapshot`：生成 `build/keel/agent/` 下的只读、分区化项目快照，供 agent 按需检查能力、输入、所有权、运行时、分析和诊断。
- `keelPlan`：根据当前输入生成 `build/keel/plan.json`，用于审阅生成输出和所有权。
- `keelGenerate`：按计划生成 checked-in source 或 output artifact。
- `keelGenerateSources`：生成参与源码集的 generated source。
- `keelUpdate`：支持未提交输入，按纯生成快照或 `keel.lock/v2` 的输入指纹重放基线，对 `SHARED` 文件做三方合并，`ANNOTATED` 仅允许添加声明注解和安全导入，`OWNED` 文件漂移时拒绝覆盖。
- `keelAccept`：冲突解决后显式确认，按已渲染输入指纹与最终源码字节更新锁。
- `keelAnalysisPlan`：生成 `build/keel/analysis-plan.json`。
- `keelAnalysisGenerate`：生成固定在 `build/keel/views/flows/` 的 Flow JSON、archify candidates 与 detail 子图。
<!-- /CAPABILITY_CONTRACT:PUBLIC_TASKS -->

精确字段、输出路径和任务关系见 [Gradle plugin reference](docs/public/reference/gradle-plugin.md) 与 [keel.yaml reference](docs/public/reference/keel-yaml.md)。

[MIT 许可证](LICENSE)
