# 目标

让 PR 影响传播反映当前工程职责，帮助 Agent 从实际差异发现还需核查的消费者。现有六面合并了独立演进的模块，而且直接修改可能遮蔽另一项变更对同一消费者的影响。

# 范围

## 目录结构

### 修改
- `.agents/skills/keel-development/impact/`：职责、路径和影响关系共用一份事实，区分代码归属与投影。保留产品测试与交付模板、改名两侧及未分类生产路径的既有判断。
- `.agents/skills/keel-development/scripts/`、`references/verification.md`、`proofs/Impact.lean`：按需对齐本地分析、PR 校验、回归与现有证明；检查创建 PR 和 CI 消费链。
- `.github/PULL_REQUEST_TEMPLATE.md`：不再预填六个已验证无需修改；让实际影响决定说明内容。
- `docs/comet/specs/capability-contract-governance/spec.md`：通过 Native 更新现行契约，不重写历史。

- `.agents/skills/keel-development/references/change.md` 和开发入口：将预判放在需求讨论期而不是生成 PR 时，复用已有 brief；不修改受管 Comet Skill。

## 已决定：C，职责摘要与关键消费者关系结合

讨论中先查实现和消费者，再共同核对预计修改、预计不改及依据。确认时保留原判；PR 以实际变更与验证结果对照预判，解释新增、减少或改变的影响，为改进探索和设计提供依据。

## 本轮影响预判

预计修改：开发治理（CapabilityContractFacts.kt:169-177 将独立职责合并，impact.ps1 以节点相减遗漏同一消费者，validate-pr-body.ps1:120-133 强制全表，现有证明与回归依赖旧规则）、模板（第 29 行起预填六项）、开发 Skill 讨论指引及治理 Spec（第 18、174 行明确旧口径）。
预计保持：CI 第 134 行和 create-pr.ps1 第 148-150 行复用相同校验器，保留事实与差异参数；创建入口未提供事实的路径需避免静默退化。#245 归档目录保留 brief.md，引用原判无需另建台账。下游 Skill 校验消费事实文件，保持非治理字段及使用指导不变并回归验证；不修改产品的运行或生成行为。

# 非目标

不重组产品模块、不另建全量能力台账、不引入新工作流或全局 Skill、不改变审批合并授权、不回填历史 PR 或改写 Archive。不把文本校验当行为验证。

# 验收示例

- 设计时已检查相关消费者并记录预计修改或无需修改的判断及依据，不以待查清单代替，实质不确定项在确认前解决，随 Shape 展示；交付时仍可引用确认时的预判，不用最终差异倒填。没有历史预判时显式说明，不伪造。
- 实际职责区分 Model、Contract、Generator、Regeneration、Runtime、Analyzer、Tooling（可辨 CLI 与 Gradle）、AgentFacts、Public Docs、下游 Skill 和内部治理。只列涉及内容，保留改名两侧、测试与交付模板、未归属生产路径核查。
- PR 按实际职责摘要并对照关键来源与消费者。预计不改且验证成立算命中；新增、预计修改却未改或关系改变须有原因和依据。无偏差不强制复盘，偏差本身不阻断。
- 直接改过某消费者不能抵消另一来源对它的核查责任。缺失已知必要关系、漏报直接变更、偏差无解释或占位证据须给出定位诊断；未运行不能算已验证。
- 同一差异的本地分析、创建 PR 与 CI 校验一致。用 #245、#253 的差异和模拟缺项验证，包含纯测试与治理变更，不要求 CI 访问本机记忆或运行 Comet。
