# 目标

将 Kotlin 声明合并使用的编译器与下游 Gradle 构建类路径隔离。

# 范围

## 目录结构

### 修改

tooling/keel-gradle-plugin 的依赖、任务执行和消费端测试；按需调整 regeneration/keel-regeneration 的执行边界。现状：runtimeClasspath 经再生成模块传入 kotlin-compiler-embeddable:2.2.20。

# 非目标

不屏蔽警告，不移除合并能力，不要求业务工程自行排除依赖或修改现有调用方式。

# 验收示例

1. 通过插件依赖图和实际消费工程核实 Keel 不再把编译器带入业务构建类路径，原警告不再由 Keel 引起。
2. 在真实 Gradle 调用中验证更新、接纳和 Kotlin 声明合并，保留手写实现，冲突仍可诊断。
3. 验证历史基线回放和内部样例构建，现有 CLI 再生成行为保持有效。
