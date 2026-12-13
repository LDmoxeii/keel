# 工程脚手架合同

## 目标

`keel new` 是 Keel 的冷启动入口：从一个随发行版发布的 archetype，在空目录生成可直接编译的多模块 Spring Web 工程。`cap4k-template` 仓库不再存在，模板不再作为独立产品维护。

## 产品边界

- 只生成骨架、构建脚本、`keel.yaml` 与初始模型切片，不生成业务代码。
- archetype 与 CLI 同版本发布，不再有独立的模板仓或模板版本线。
- 生成工程引用 Keel 制品时使用 `io.github.ldmoxeii:keel-*`，Gradle 插件为 `io.github.ldmoxeii.keel.pipeline`。`com.only4.keel` 是框架的源码包名前缀，不是 Maven 组名，也不限定业务工程的包名。生成物若引用 only-engine 的运行时常量，该依赖同时写入基线。
- 依赖基线取最小可编译集：生成物直接引用的模块 + Spring Boot Web/JPA + 测试基线。security、openapi、actuator、observability 不在基线内。

## 命令

```text
keel new --project <dir> [--group <g>] [--artifact <a>] [--package <p>] [--name <n>]
```

## 行为要求

- **R1** 目标目录不存在时创建；存在且非空时失败，不覆盖任何既有文件。
- **R2** 生成 `settings.gradle.kts`、gradle wrapper、根 `build.gradle.kts`、`contract` / `domain` / `application` / `adapter` / `start` 五个模块、`keel.yaml`、`model/_shared.model.yaml`。
- **R3** 生成的 `keel.yaml` 不含 `sources`，`model.dir` 指向 `model`。
- **R4** 生成完成后 `./gradlew build` 通过，不需要人工补依赖。
- **R5** 坐标与包名默认由目录名派生，可被参数覆盖；派生结果必须是小写 kebab 或点分形式。
- **R6** 与 `render` / `update` / `accept` 共用同一配置加载器，不引入第二套配置解析。
- **R7** Gradle Wrapper 的版本与 Keel 仓库保持一致，使用同一个 `distributionUrl`。
- **R8** 生成的 `model/_shared.model.yaml` 只含 `project` 与空 `contexts`，不含聚合定义。

## 失败语义

- 目录非空、坐标非法、目标不可写：退出 2，消息含目标路径。
- 生成中途失败：已写文件保留，消息列出失败步骤；不留下半截 `keel.yaml`。

## 与其他合同的关系

- `keel.yaml` 语义沿用集群配置合同。
- 生成产物进入 `keel render` 或 `keel update` 的既有链路，不新增旁路。

## Requirement: first-run-help CLI 获取、帮助与启动语义

保留发行版与内置五模块 archetype，公开入口是 `keel new`。文档提供 Windows PowerShell/Unix 通过真实分发启动脚本查版本及创建空目录的流程，无 PATH、无需先构建业务项目；源码检出可用已存在的 installDist。`new --help` 和 `-h` 在不提供 `--project` 时以 0 退出且不写盘，解释参数、默认值、派生、固定布局和最短示例；非法参数、非空目标仍拒绝。指出业务版本的 Gradle 单一来源，布局配置不等于重组工程。

## Requirement: default-kotlin-rendering Kotlin 默认模板质量

Endpoint Handler 的父接口和方法用无歧义导入的发布契约短名，冲突时仍使用正确身份、不多余 import，不改 TODO 和显式业务转换。受管目录的多行绑定与 UUID7 allocate/validate 括号按结构缩进；检查其他分支，保持值及行为。

## Requirement: model-driven-aggregate 模型自带聚合生成意图

装配后的模型含聚合即规划和渲染实体、Strong ID、工厂、行为、Schema、仓储和相应受管产物；空模型不产出聚合。`generators.aggregate: {}` 不再是开关，不在模板预填，也无 opt-out；其他真正的 provider 选项不替代模型意图，非模型输入按自身现有合同处理。

## Requirement: runnable-jpa-web-scaffold 默认 Web/JPA 工程接线

模板按模块职责声明最小编译与运行依赖。domain 对外暴露 S* 所需 Keel JPA、Spring Data JPA 和 Jakarta Persistence 类型及版本约束，adapter 直接依赖 typed HTTP/MVC API，start 用 HTTP starter 注册显式提供的 Binding；Gradle 接入构建托管 Kotlin。不把 start 依赖错误地当作 adapter 编译路径。无空模型自造业务代码、无兄弟目录、无 mavenLocal、无默认第三方应用能力。父级在隔离候选依赖仓进行真实冷启动，不把候选依赖仓写入用户模板。

