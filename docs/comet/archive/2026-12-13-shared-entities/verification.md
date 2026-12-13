---
generated_from_state_version: 1
---

# Verification

## Current result

- Result: **Archived**
- Verification status: **Checks completed; result confirmed**
- Goal cycle: 1
- Iteration: 1
- Verifier attempt: 1
- Completed: 2026-12-13T18:52:28+08:00
- Summary: 独立只读核验 shared-entities（A4–A7）通过。已对照原始请求、父控制器 brief、children.yaml、源码归属及 Kotlin 合并完整目标，审查基线 4b4af180 至候选的 18 个文件变更，涉及实体规划、声明合并、映射 IR、CLI 核验、模型投影及测试。上次三个缺口均已修复。复用有效构建记录，未重复执行 Gradle，未修改源码、提交或操作官网及父状态。git diff --check 通过，工作树干净。

## Acceptance

| ID | Result | Source | Criterion | Reason |
| --- | --- | --- | --- | --- |
| A4 | passed | brief.md | 聚合根和子实体按原完整类名生成到领域模块的入库源码目录，归属为 SHARED。新项目和已有 v2 锁的项目都能用 CLI 和 Gradle 安全更新，清理构建目录后仍能编译。旧构建产物不参与重复编译，目标路径被非受管文件占用时不覆盖。 | 根和子实体按原类型身份进入领域 SHARED 源码，迁移、清理、编译及非受管占位保护证据有效。 |
| A5 | passed | brief.md | 在真实 SHARED 实体上分别演练仅改公司模板、仅改模型、两者同时改：统一调整父类或类注解，紧邻带注解属性插入字段并重映射列。非竞争的手写接口、额外属性、类与字段注解、作用位置、参数、导入、方法和 LF/CRLF 保留且不重复、不串位；连续未提交更新和清理重放收敛。 | 模板、模型及联合更新保留手写增强与换行；注解按声明及作用位置对齐，同名不同位置不再误冲突。 |
| A6 | passed | brief.md | 删除或改名被增强成员、身份不明、双方竞争同一父类或注解、导入不安全时不猜测或静默丢弃。真实冲突可定位且锁不前进，解决后可 accept。快照只含纯生成结果，预览不写盘，主动删除不复活，未受管路径和无关 OWNED 文件仍受保护。 | 删除、改名、身份歧义和竞争修改显式冲突，覆盖仅改变导入绑定的父类竞争；锁、恢复和文件保护符合要求。 |
| A7 | passed | brief.md | 独立只读核验允许项目父类、接口、额外技术属性、注解及方法。删除业务声明、更改模型类型、长度、必填、唯一性、表列、写入标记、主键分配、关联或转换映射须定位偏差；覆盖错误模板和手改后已 accept 两种路径，不能只对比定制模板本身。 | 独立编译 IR 区分合法项目增强与业务映射偏差，错误模板、已接纳手改及 JVM Transient 均能定位。 |

## Checks

| Agent-reported check | Result | Execution and evidence | Acceptance | Why it ran |
| --- | --- | --- | --- | --- |
| SHARED 源码归属与 v2 迁移 | passed | 复查 git diff 4b4af180 HEAD 及 build/final.log、suite.log、first-final.log。EntityArtifactPlanner 改用领域模块入库源码规划；sharedEntityMigratesFromGeneratedV2WithGradleAndCli 和新项目构建通过，覆盖旧副本清理、目标占用保护及迁移。 | A4 | — |
| 声明作用位置、导入竞争及真实实体重放 | passed | 复查 build/a34-merge.log：离线运行 core:test --tests '*regeneration.*' 和 gradle-plugin:test --tests '*KeelRegenerationTest.sharedEntityTemplateModelAndCleanReplay'，15 项通过。核对 PSI 实现及断言，field/get 双向独立、分组注解、同位置竞争、仅换显式导入造成父类或注解竞争均有覆盖，真实 Order 重放收敛。 | A5, A6 | — |
| 锁、快照及文件保护 | passed | 复查 build/final.log 的 KeelRegenerationTest 和候选更新引擎差异。纯基线恢复、预览、主动删除、占位保护、OWNED 漂移、未解标记拒绝及解决后 accept 均通过；本轮修复未改变锁与快照协议。 | A6 | — |
| JVM Transient 独立核验 | passed | 复查 build/a34-ir.log，StructuralVerificationCompilerTest 两项通过。解析 build/a34-transient.log 中 keel verify --project build/evidence 的结果，CatalogListing.kt:43 唯一 signature-mismatch 同时包含 Column 与 kotlin.jvm.Transient；核对 IR 按解析后完整类型采集。 | A7 | — |
| 业务约束映射核验矩阵 | passed | 复查 build/final.log 的 entityMappingUsesResolvedCompilerValues 及其断言；解析 build/evidence-positive.log、evidence-bad.log、evidence-accepted.log，分别得到 0、4、5 项偏差。实体期望基线禁用项目模板覆盖，不以接纳结果作为正确性依据。 | A7 | — |

### Builder-reported evidence

These are Builder reports, not Runtime check receipts or independent verification results.


## Blockers

_None._

## Risks and skipped work

_None reported._

## Previous iterations

_No previous iterations._



## Conclusion

独立只读核验 shared-entities（A4–A7）通过。已对照原始请求、父控制器 brief、children.yaml、源码归属及 Kotlin 合并完整目标，审查基线 4b4af180 至候选的 18 个文件变更，涉及实体规划、声明合并、映射 IR、CLI 核验、模型投影及测试。上次三个缺口均已修复。复用有效构建记录，未重复执行 Gradle，未修改源码、提交或操作官网及父状态。git diff --check 通过，工作树干净。
