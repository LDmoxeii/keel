---
generated_from_state_version: 8
---

# 验证

## 当前结果

- 结果: **已归档**
- 验证情况: **已在实现会话中完成验收**
- 目标周期: 1
- 迭代: 1
- 验证器尝试次数: 1
- 完成时间: 2026-12-14T03:12:37.798Z
- 摘要: 对照现行 parentRef 和 references 契约处理 13 项。移除旧 lazy、父引用显式类型、显式一对一、多对多四项（输入不再存在）；父列歧义由 owned parent binding fails with more than one parent ref 覆盖；默认多对一、FK 可空、驼峰 ID、引用与标量共存、显式关联可空五项改验强类型 ID 字段、名称和可空性，不生成导航属性；三种命名碰撞改用真实 owned 集合。移除无效显式类型和 lazy 测试参数。

## 验收

| 编号 | 结果 | 来源 | 验收项 | 原因 |
| --- | --- | --- | --- | --- |
| A1 | passed | brief.md | 逐项对照 13 个用例与现行契约，交付中给出保留、重写、移除或待决的理由；重复项指明替代覆盖。 | 对照现行 parentRef 和 references 契约处理 13 项。移除旧 lazy、父引用显式类型、显式一对一、多对多四项（输入不再存在）；父列歧义由 owned parent binding fails with more than one parent ref 覆盖；默认多对一、FK 可空、驼峰 ID、引用与标量共存、显式关联可空五项改验强类型 ID 字段、名称和可空性，不生成导航属性；三种命名碰撞改用真实 owned 集合。移除无效显式类型和 lazy 测试参数。 |
| A2 | passed | brief.md | 对仍有效的行为恢复或改写测试，发现实现违约时修复；仅移除已明确废弃或等价覆盖的用例。 | 重写引用字段和 owned 集合撞名回归，含直名、驼峰转换、集合之间重名的准确诊断，不恢复旧接口。 |
| A3 | passed | brief.md | 运行装配器测试及受影响的生成消费端检查，核对失败和跳过数，不把停用或未决用例计作通过。 | 装配器 XML 118/118，失败、错误、跳过均为零。生成器核心、聚合规划与模板消费测试通过。 |

## 检查

| Agent 报告的检查 | 结果 | 执行与证据 |
| --- | --- | --- |
| 契约对照及下游验证 | passed | kq3/keel: ./gradlew.bat --offline :generator:keel-generator-core:test :generator:plan:keel-generator-plan-aggregate:test --tests '*AggregateArtifactPlannerTest' :generator:keel-generator-renderer-pebble:test --tests '*AggregateCreationTemplateTest' 通过，见各模块 build/test-results/test。此前临时启用旧用例有13个失败；现 DefaultCanonicalAssemblerTest 118项通过，无跳过。 |

### Builder 报告的证据

以下为 Builder 报告，不等同于 Runtime 检查凭据或独立验收结果。

- 契约对照及下游验证: passed — kq3/keel: ./gradlew.bat --offline :generator:keel-generator-core:test :generator:plan:keel-generator-plan-aggregate:test --tests '*AggregateArtifactPlannerTest' :generator:keel-generator-renderer-pebble:test --tests '*AggregateCreationTemplateTest' 通过，见各模块 build/test-results/test。此前临时启用旧用例有13个失败；现 DefaultCanonicalAssemblerTest 118项通过，无跳过。

## 阻塞项

_无。_

## 风险与跳过的工作

_未报告风险。_

## 之前的迭代

| 目标周期 | 迭代 | 尝试 | 结果 | 未解决项 | 摘要 | 完成时间 |
| ---: | ---: | ---: | --- | --- | --- | --- |
| 1 | 1 | 1 | pass | — | 对照现行 parentRef 和 references 契约处理 13 项。移除旧 lazy、父引用显式类型、显式一对一、多对多四项（输入不再存在）；父列歧义由 owned parent binding fails with more than one parent ref 覆盖；默认多对一、FK 可空、驼峰 ID、引用与标量共存、显式关联可空五项改验强类型 ID 字段、名称和可空性，不生成导航属性；三种命名碰撞改用真实 owned 集合。移除无效显式类型和 lazy 测试参数。 | 2026-12-14T03:12:37.798Z |



## 结论

对照现行 parentRef 和 references 契约处理 13 项。移除旧 lazy、父引用显式类型、显式一对一、多对多四项（输入不再存在）；父列歧义由 owned parent binding fails with more than one parent ref 覆盖；默认多对一、FK 可空、驼峰 ID、引用与标量共存、显式关联可空五项改验强类型 ID 字段、名称和可空性，不生成导航属性；三种命名碰撞改用真实 owned 集合。移除无效显式类型和 lazy 测试参数。
