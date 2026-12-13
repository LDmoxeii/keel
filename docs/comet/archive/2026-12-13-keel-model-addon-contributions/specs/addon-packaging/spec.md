# 扩展件归属合同

## 目标

扩展件按「生成物引用谁的 API」归属（D-042）。本期把 validator 上收 keel，把 enum-translation 留在 only-engine。

## 归属判定

- 生成物引用第三方标准（jakarta.validation 等）→ 进 keel。
- 生成物引用 only-engine 自身运行时类型 → 留 only-engine。
- 依赖方向保持单向：`only-engine → keel`，keel 不依赖 only-engine。

## 本期变更

- validator：把 `OnlyEngineValidatorAddonProvider`、`cap4k/addons/only-engine-validator/validator.kt.peb` 及其测试移入 keel，addon id 与 `manifestFile` 选项保持不变，仍可通过 `keel.yaml` 的 `contributions` 配置。不再需要外部 addon jar 挂在 `keelPipeline` 上。
- enum-translation：`OnlyEngineEnumTranslationAddonProvider` 与 `enum_translation.kt.peb` 保留在 only-engine，通过既有扩展入口接入。
- POC 的 `onlyEngineAddonJar` 属性及其校验删除。

## 交付形态

本能力跨两个仓库，因此本 change 产出两个 PR：cap4k 与 only-engine。两者合并后才能认为 validator 只有一个来源。

- cap4k PR：validator 生成物与模板、POC 配置移除。
- only-engine PR：删除 validator 模块及其引用；enum-translation 原样保留。

## 行为要求

- **R1** 去掉 addon jar 后，POC 生成产物与拆分前逐字节一致（产物树哈希相同）。
- **R2** only-engine 在自身工作区构建通过。`engine-cap4k-addon` 不再包含迁出的 validator provider、模板、注册项或专属测试；该条款不涉及 only-engine 其他模块的验证功能。
- **R3** keel 构建不出现对 only-engine 的依赖。
- **R4** 扩展加载仍支持 `--plugin <jar>`；未被上收的扩展继续通过该入口生效。
- **R5** TestKit 的 fixture 解析配置不因本次变更改变仓库坐标，只改变解析来源。

## 失败语义

- 扩展 jar 缺失或无法加载：沿用 `PipelineExtensionLoadException`，退出 2。

## Requirement: addon-model-extension-input 类型化装配、保留字段和来源

模型 `extensions.<extension-id>.<contribution-id>` 承载制品输入。核心验证扩展入口类型和明确归属、保留私有字段结构与源位置，私有语义由 add-on 校验；核心区继续严格。模型声明经现有安装和贡献身份送给对应 add-on，不创建通用回调。只读装配在缺少 add-on 时保留数据并能诊断。

## Requirement: validator-model-move 官网 Validator 的唯一制品来源

本条替代既有“本期变更”中要求保留该 Validator `manifestFile` 选项的旧产品约定。官网改用模型声明，删除旧路径、项目相应外置声明与两套输入的合并语义；仍生成同名同包 Validator/注解，手写 isValid、命令引用和运行时 schema JSON 不动。用另一外部贡献验证通用机制，不修改核心 DSL。

## Requirement: addon-regeneration-safety 重规划指纹与缺失写入保护

只有模型扩展变化也参与完整输入身份并触发重规划。G1 的 update/accept 不得把漏装/未识别贡献当成用户删除：有受管风险时写入前失败，保留文件与锁。真正已加载 add-on 的明确删除按当前受管流程处理。

