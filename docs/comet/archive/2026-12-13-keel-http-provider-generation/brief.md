# 目标

模型声明直接生成普通 HTTP Provider Binding

# 范围

Generator、现有 HTTP runtime/Analyzer 合同及官网接入；S1 在目标分支可用后跑同链路验收。任何不存在的实际调用方以仓库调查证明，不编造项目。

## 目录与协作

- `brief.md`：范围、来源、验收。
- `specs/endpoint-http-binding/spec.md`：完整目标行为。
- 关联规格由 Runtime 根据同目录 `delta.yaml` 生成。

## Source coverage

来源：`D:/code/only-workplace/qifu-website/issue.md` 的下列节及本批用户决定。源章节的复现路径与手改样例仅作证据。

| 来源 | 读取 | 行为或分类 | 目标规格 Requirement | 验收 | 状态与原因 |
| --- | --- | --- | --- | --- | --- |
| #10 | complete | 普通 HTTP 模型是代码及实际路由来源 | model-owned-http-route, http-wire-mapping, http-real-integration | A1–A2 | covered；手写试验件仅作替代证据 |
| 用户 D3=A、#16 HTTP 交界 | complete | HTTP 独立于内部返回类型，保存返回 204 | http-wire-mapping, http-real-integration | A3 | covered；不保留旧 body |

# 决策

- 只有 `qifu-website` 验收和接入；不建兼容层。隔离副本通过后按 D4 在官网合规本地分支接入，保留已有改动；不推送官网、不部署、不改实际数据库。
- Q9 已授权接受通过的结果、归档、推送 Keel 合规分支、经 `scripts/create-pr.ps1` 建 PR、必要检查和保护规则通过后合并；未授权工作区清理或发布。
- 核对 Runtime、Generator、Analyzer、AgentFacts、Public Docs、Skill 的传播闭包，报告具体证据。

# 非目标

不做全量 hand-written mapping DSL、旧路由别名、开关、路由目录、Controller、RPC 或全局无体策略。

# 验收标准

- **A1** 模型直接在 adapter 生成 typed Binding，不用开关；普通 JSON 用 MVC，空输入不读 JSON；冲突明确报错且修改/删除路由没有旧注册。
- **A2** 真实启动后 `/website/demands` 命中既有 Handler；旧路由无别名，租户/角色及异常语义正确，Analyzer 恰好识别一条有效入口并关联其 Handler。
- **A3** 官网保存配置真实 HTTP 成功响应 204 且空；模型、Handler 和现有调用方不依赖 success 字段，错误不伪装成功，其他端点不因内部 Unit 自动改状态。
