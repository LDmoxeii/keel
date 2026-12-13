# 如何使用历史资料

查当前用法，读[使用入口](../public/index.md)。查产品取舍，读[产品定位](../keel/keel-product-family-positioning.md)。查某项能力的已接受目标，读[正式契约](../comet/specs/)。以下资料解释过去为什么这样做，不能代替当前实现和验证。

## 哪些经验还值得复用

| 要做的变更 | 今天要检查什么 | 当时的取舍和验证 |
| --- | --- | --- |
| 调整实体模板或生成目录 | 先判断[源码归属](../comet/specs/keel-domain-source-ownership/spec.md)，再分别改变模型、模板、两者。检查成员方法和注解是否保留，冲突是否明确报告。 | [早期方案](../superpowers/specs/2026-04-28-cap4k-generated-source-output-and-entity-behavior-split-design.md)要保护手写行为。应保留这个目标，不要恢复默认拆出行为文件的做法。看[领域源码验收 A5、A8、A10](../comet/archive/2026-12-13-keel-domain-authoring/verification.md)和[产物归属复核 A14](../comet/archive/2026-12-13-ownership-review/verification.md)。 |
| 修改命令执行、持久化或事件释放 | 分别验证嵌套命令共享工作单元、同步失败整体回滚、提交后可靠工作独立失败。按[执行契约](../comet/specs/application-execution-uow-stabilization/spec.md)检查，不因使用事件就推断是异步。 | [工作单元设计](../superpowers/specs/2026-07-30-cap4k-application-execution-and-uow-stabilization-design.md)与[提交边界复核](../comet/archive/2026-08-01-audit-pr-149-application-execution-uow/verification.md)。其中字段策略已变化，不照搬旧的刷新阶段。 |
| 改动生成的持久化代码 | 除了对比文本，在[原生持久化示例](../../generator/examples/native-persistence/check.ps1)中编译并运行生成实体。业务映射能否工作，不能只看渲染结果。 | [编译级验证动机](../superpowers/specs/2026-04-15-cap4k-design-generator-compile-level-integrated-verification-hardening-design.md)与[真实映射验收 A12、A13](../comet/archive/2026-12-13-keel-domain-authoring/verification.md)。 |
| 联调下游工程 | 本地替换依赖、集成分支、发布目的地是不同问题。按[交付约定](../../.agents/skills/keel-development/references/delivery.md)联调，不把本机路径或发布凭据写进模板。 | [单主线设计](../superpowers/specs/2026-07-28-cap4k-single-mainline-release-governance-design.md)与[发布流程验收](../comet/archive/2026-07-28-single-mainline-publishing/verification.md)。 |

## 追溯旧路径

- 从公开入口撤下的页面保留在本目录的 [public](public/) 下，沿用原相对路径。例如旧报告中的 原概念索引对应[此页](public/concepts/index.md)。历史页面中的“当前”指写作时的版本。
- [Cap4k 编写技能评审](reviews/cap4k-skills.zh-CN-review.md)保留当时的文件名和判断，不参与技能发现。
- 核查当时的原文时，使用归档对应的 Git 快照。例如以下命令可查看本次整理前的页面。不要改写旧验收报告中的路径或据此重启旧变更。

```powershell
git show 6fb65414:docs/public/concepts/index.md
```
