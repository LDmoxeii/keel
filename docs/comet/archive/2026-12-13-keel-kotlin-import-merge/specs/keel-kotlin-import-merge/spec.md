# 受管 Kotlin 显式导入的局部三方合并

## Requirement: checked-in-kotlin-import-union 限定输入与候选合并

沿用已落地再生成引擎的唯一纯 Base、Ours 和 Theirs。仅受管 shared Kotlin 源上，准确识别三方普通显式 import 块，两侧相对 Base 都只新增且无简单名冲突时保留双方新增、去重且稳定排序。正文继续原文本三方合并。

## Requirement: unsafe-imports-use-normal-conflict 不可靠输入保留原冲突处理

删除、替换、异包同名、别名、星号、无法无损保留的注释及不能可靠识别的语法不进行语义裁决，使用原文本合并和冲突标记。保持 Ours 换行风格和无关行；重复 update 稳定，不更改锁状态决策。
