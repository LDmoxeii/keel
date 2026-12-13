---
generated_from_state_version: 8
---

# 验证

## 当前结果

- 结果: **已归档**
- 验证情况: **已完成检查，验证结果已确认**
- 目标周期: 1
- 迭代: 1
- 验证器尝试次数: 1
- 完成时间: 2026-12-13T05:57:48.669Z
- 摘要: 独立只读验收候选 ae43c361，A1–A3 全部通过。复用匹配的真实检查并补充代码及官网差异审查；未重跑测试、访问真实数据库、修改文件或提交验收结果。

## 验收

| 编号 | 结果 | 来源 | 验收项 | 原因 |
| --- | --- | --- | --- | --- |
| A1 | passed | brief.md | 扩展内的私有内容与文件位置到达正确贡献并经其校验；核心字段拼错仍诊断；外部 add-on 无需修改核心 DSL。 | 模型装配保留私有结构、文件与声明路径，按扩展及贡献双重身份分发；外部插件实际渲染和私有校验通过，核心字段拼写错误仍返回 MODEL_SHAPE。 |
| A2 | passed | brief.md | 真实官网模型副本改用 model extension 后生成同包同名制品，旧外置声明和 manifestFile 生产路径删除，手写校验及 JSON 资源不变。 | 官网副本和实际接入均采用 extensions.keel.only-engine-validator；旧声明与 manifestFile 生产路径删除。ValidComplexSiteConfig 同包同名，44 个受管文件及手写校验、命令引用、JSON 资源保持不变。 |
| A3 | passed | brief.md | 只改扩展声明使生成身份改变并重新规划；缺少关联 add-on 时只读保留且诊断，update/accept 不删文件、不推进锁，明确删除仍走受管语义。 | 扩展内容参与规范模型摘要及生成身份；仅改声明触发重规划。缺失贡献时只读保留并诊断，update/accept 在写入前检查当前及基线归属，漏装和声明同时缺失均保持源码、锁、pending 不变；已安装贡献的明确删除按受管流程执行。 |

## 检查

| Agent 报告的检查 | 结果 | 执行与证据 | 验收项 | 执行原因 |
| --- | --- | --- | --- | --- |
| 模型装配、插件、Validator、再生成与 G3 回归 | passed | 复用候选 ae43c361 Gradle 回归；build/g4/regression.log:812-845,1070 确认再生成五项、外部插件及内置 Validator 通过；KeelModelLoaderTest.xml:6,13 确认核心严格校验及私有结构保留。 | A1, A2, A3 | — |
| 官网副本 HTTP 与 G3 组合 | passed | 复用 qifu-g4-a3a3997 的 :start:test --tests '*MediatorShapesHttpTest'；build/g4/qifu.log:262、check.log:4，H2 HTTP 2/2。 | A2 | — |
| 独立候选锁、CLI 重规划与渲染 | passed | 复用完整插件 CLI update、render、evidence；build/g4/render-final.log:2 渲染 61 项，check.log:4 确认 44 个受管路径及内容、Validator 和锁身份一致。 | A1, A2, A3 | — |
| Gradle 完整插件类路径和 CLI 锁一致 | passed | 复用 g4Classpath、keelUpdate；build/g4/q-full.log:255、check.log:4。HTTP 的 UP-TO-DATE 不另计为执行。 | A2, A3 | — |
| 官网制品及资源逐字节核验 | passed | 复用 python build/g4/check.py；build/g4/check.log:4 确认受管源码、Validator、CLI/Gradle 锁及 evidence 一致。 | A2, A3 | — |
| 能力合同与投影 | passed | 复用 build/g4/{export,validate-capability-contract,validate-keel-skills,validate-current-runtime-facts,test-capability-contract,workflow}.log。Generator、Public Docs modified；Runtime、Analyzer、AgentFacts、Skill verified-no-change，未改变运行时 API、分析规则、事实目录或技能路由。 | A1, A2, A3 | — |
| 交付范围及旧调用清查 | passed | 复用 git diff --check f74d2de5 HEAD 与旧调用 git grep；独立核对 HEAD=ae43c361，Validator provider 仅消费 modelInputs，不再读取 manifestFile。 | A1, A2, A3 | — |
| ./gradlew.bat -PkeelCheckout=C:/Users/LD_moxeii/.codex/worktrees/keel-model-addon-contributions/keel --offline --max-workers=2 keelUpdate keelAccept :start:test --rerun | passed | 复用 D4 官网 c2780f2，D:/code/only-workplace/qifu-website/build/g4-actual.log:190,193,250-284，0 更新、删除、抑制，accepted 44，测试任务实际执行且构建成功。隔离副本未加 --rerun。 | A2, A3 | — |
| git diff f74d2de5 HEAD；官网 git diff --name-status a3a3997 c2780f2 | passed | 核对 KeelModelLoader、DefaultPipelineRunner、CanonicalYaml、Generation、KeelUpdateEngine、KeelAcceptEngine；官网仅删除 codegen/validators.json，修改 keel.lock、keel.yaml、model/website-template.model.yaml，业务源码与资源无差异。 | A1, A2, A3 | 独立确认批准 Shape 的归属、写入前保护和 D4 实际迁移范围。 |

### Builder 报告的证据

以下为 Builder 报告，不等同于 Runtime 检查凭据或独立验收结果。

- 模型装配、插件、Validator、再生成与 G3 回归: passed — cwd=C:/Users/LD_moxeii/.codex/worktrees/keel-model-addon-contributions/keel; ./gradlew.bat --max-workers=2 :model:keel-model-loader:test :model:keel-model-schema:test :generator:keel-generator-api:test :generator:keel-generator-config:test :generator:keel-generator-core:test :generator:source:keel-generator-source-model:test :generator:keel-generator-cli:test :generator:keel-generator-gradle-plugin:test --tests '*KeelRegenerationTest' --tests '*PipelineExtensionLoaderTest' --continue；BUILD SUCCESSFUL in 2m 6s，132 tasks。见 build/g4/regression.log。CliPluginLoadingTest 验证外部 --plugin 实际渲染、私有字段诊断、Validator 内置渲染；ModelAddonRegenerationTest 5 项覆盖内容变化重规划、等价拆分/重命名/调序、双缺失和仅漏装时 update/accept 源码/锁/pending 不变、明确删除、归属篡改拒绝。
- 官网副本 HTTP 与 G3 组合: passed — cwd=C:/Users/LD_moxeii/.codex/worktrees/keel-model-addon-contributions/qifu-g4-a3a3997; ./gradlew.bat --max-workers=2 "-PkeelCheckout=C:/Users/LD_moxeii/.codex/worktrees/keel-model-addon-contributions/keel" :codegen:website-audit-policy:jar :codegen:website-http-mock:jar :start:test --tests '*MediatorShapesHttpTest'；成功，H2 HTTP 2/2，无跳过。C:/Users/LD_moxeii/.codex/worktrees/keel-model-addon-contributions/keel/build/g4/qifu.log。
- 独立候选锁、CLI 重规划与渲染: passed — cwd=C:/Users/LD_moxeii/.codex/worktrees/keel-model-addon-contributions/keel; ./gradlew.bat --max-workers=2 :model:keel-model-loader:test :model:keel-model-schema:test :generator:keel-generator-api:test :generator:keel-generator-config:test :generator:keel-generator-core:test :generator:keel-generator-cli:test --tests "*CliPluginLoadingTest" :generator:keel-generator-cli:distZip --continue 成功，解压到 build/g4/cli；git -C C:/Users/LD_moxeii/.codex/worktrees/keel-model-addon-contributions/qifu-g4-a3a3997 archive --format=tar --output=$PWD/build/g4/qifu.tar a3a3997 -- . ':!keel.lock'，独立空 Git 基线 build/g4/adoption 应用 qifu-g4.patch，CLI update 采纳 44、创建 0。使用 classpath.log 中四个 G4_PLUGIN 逐个传 --plugin：keel update --project C:/Users/LD_moxeii/.codex/worktrees/keel-model-addon-contributions/keel/build/g4/adoption；严格对比原锁 outputs/suppressed 完全相等后仅在副本使用候选锁。keel update --project C:/Users/LD_moxeii/.codex/worktrees/keel-model-addon-contributions/qifu-g4-a3a3997 --dry-run：0 写、0 删、44 跳过；keel render --project C:/Users/LD_moxeii/.codex/worktrees/keel-model-addon-contributions/qifu-g4-a3a3997 --out C:/Users/LD_moxeii/.codex/worktrees/keel-model-addon-contributions/keel/build/g4/rendered-final 渲染 61 项；keel evidence --project C:/Users/LD_moxeii/.codex/worktrees/keel-model-addon-contributions/qifu-g4-a3a3997 --layer l0 --stdout 指纹与锁相同。见 build/g4/{g1,adoption,adoption-full,dry-full,render-final}.log 和 q-evidence.json。
- Gradle 完整插件类路径和 CLI 锁一致: passed — cwd=C:/Users/LD_moxeii/.codex/worktrees/keel-model-addon-contributions/qifu-g4-a3a3997; ./gradlew.bat --max-workers=2 "-PkeelCheckout=C:/Users/LD_moxeii/.codex/worktrees/keel-model-addon-contributions/keel" -I C:/Users/LD_moxeii/.codex/worktrees/keel-model-addon-contributions/keel/build/g4/classpath.gradle g4Classpath；./gradlew.bat --max-workers=2 "-PkeelCheckout=C:/Users/LD_moxeii/.codex/worktrees/keel-model-addon-contributions/keel" keelUpdate :start:test --tests '*MediatorShapesHttpTest'；均成功，updated 0, deleted 0, suppressed 0，HTTP 本次 UP-TO-DATE。C:/Users/LD_moxeii/.codex/worktrees/keel-model-addon-contributions/keel/build/g4/classpath.log、q-full.log。
- 官网制品及资源逐字节核验: passed — cwd=C:/Users/LD_moxeii/.codex/worktrees/keel-model-addon-contributions/keel; python build/g4/check.py；44 受管源码哈希和路径、注解/Validator 包名类名、手写 isValid 所在文件、保存命令、JSON 资源、Gradle/CLI 锁及 evidence 一致；对照 git cat-file --filters a3a3997:<path> 消除 Git checkout 换行差异。git -C C:/Users/LD_moxeii/.codex/worktrees/keel-model-addon-contributions/qifu-g4-a3a3997 apply --reverse --check C:/Users/LD_moxeii/.codex/worktrees/keel-model-addon-contributions/keel/build/g4/qifu-g4.patch C:/Users/LD_moxeii/.codex/worktrees/keel-model-addon-contributions/keel/build/g4/qifu-g4-lock.patch 通过。见 build/g4/check.log。
- 能力合同与投影: passed — cwd=C:/Users/LD_moxeii/.codex/worktrees/keel-model-addon-contributions/keel; ./scripts/export-capability-contract-facts.ps1；以下脚本均带 -FactsFile build/keel/capability-contract-facts.json：./scripts/validate-capability-contract.ps1、./skill/scripts/validate-keel-skills.ps1、./scripts/validate-current-runtime-facts.ps1、./scripts/test-capability-contract.ps1；./scripts/test-pr-workflow.ps1 全部通过。见 build/g4/{export,validate-capability-contract,validate-keel-skills,validate-current-runtime-facts,test-capability-contract,workflow}.log。Generator、Public Docs modified；Runtime、Analyzer、AgentFacts、Skill verified-no-change：未改变运行时 API、HTTP/IR 检测或事实目录、任务注册和技能路由；evidence 使用同一 KeelLock.fingerprint。
- 交付范围及旧调用清查: passed — cwd=C:/Users/LD_moxeii/.codex/worktrees/keel-model-addon-contributions/keel; git diff --check f74d2de5 HEAD 通过；git grep -nE 'manifestFile|codegen/validators.json' -- generator model skill docs/public 无匹配；git diff --name-only f74d2de5 HEAD 见 build/g4/files.txt。
- ./gradlew.bat -PkeelCheckout=C:/Users/LD_moxeii/.codex/worktrees/keel-model-addon-contributions/keel --offline --max-workers=2 keelUpdate keelAccept :start:test --rerun: passed — 隔离 2d6bf2b 见 C:/Users/LD_moxeii/.codex/worktrees/keel-experience-integration/qifu-website/build/g4-incremental.log（未加 --rerun，真实 G5 纯快照，锁与独立全插件取证相同），实际 D:/code/only-workplace/qifu-website c2780f2 build/g4-actual.log 旧指针无效，按匹配锁与输入自重放，accepted 44，0 更新、删除、抑制，H2/真实 HTTP 四项通过，零跳过。git tree 均为 119681cb5e3658520c4d00729ff94e2dfb91d887，application/adapter/contract/domain/start 较 a3a3997 均无差异。
- 已知限制: 旧版 Validator 外置声明不再由新实现重放，本次迁移使用核验过的上一轮纯 pending；未构造旧协议兼容。

## 阻塞项

_无。_

## 风险与跳过的工作

_未报告风险。_

## 之前的迭代

| 目标周期 | 迭代 | 尝试 | 结果 | 未解决项 | 摘要 | 完成时间 |
| ---: | ---: | ---: | --- | --- | --- | --- |
| 1 | 1 | 1 | pass | — | 独立只读验收候选 ae43c361，A1–A3 全部通过。复用匹配的真实检查并补充代码及官网差异审查；未重跑测试、访问真实数据库、修改文件或提交验收结果。 | 2026-12-13T05:57:48.669Z |



## 结论

独立只读验收候选 ae43c361，A1–A3 全部通过。复用匹配的真实检查并补充代码及官网差异审查；未重跑测试、访问真实数据库、修改文件或提交验收结果。
