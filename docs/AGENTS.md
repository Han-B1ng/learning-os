# 文档维护规范

继承[根 AGENTS](../AGENTS.md)。改文档前先按[机器索引](index.yaml)确定相关专题及必要依赖。

## 元数据与状态

保留稳定 ID 和源文件的 YAML Front Matter。专题沿用 `id`、`status`、`scope`、`read_when`、`requires`、`decisions`；ADR 沿用专项格式。保持各专题职责明确，业务事实只在权威文档定义一次。

- `CONFIRMED` 表示设计已确认。
- `PROPOSED` 为候选，`TO_VERIFY` 仍需验证，`FUTURE` 属后续范围。
- `SUPERSEDED` 为整项已由后续决定替代的历史记录。正文应保留未决项及验证边界。

## ADR 与历史

新增架构决定用连续 DEC 编号，保留 Context、Decision、Constraints、Rationale、Verification、References 六节。局部修订以新 ADR 的 `amends` 标明受影响决定与范围。整项替代用 `supersedes`，原记录标为 `SUPERSEDED` 并保留历史正文。同步[专项索引](decisions/INDEX.md)。遇到现有文档冲突先核对修订，不能确认时列出来源和影响交用户评审。

## 依赖与入口

普通引用用相对链接。`requires` 只登记缺少它就无法正确理解的必要依赖；ADR 的必要依赖用 `depends_on`。关联决策用 `decisions`，文中参考链接不进入强制读取闭包。

文件新增、移动、移除或元数据改变后，同步[机器索引](index.yaml)和[人类导航](INDEX.md)。以源 Front Matter 提取注册信息，保留人工维护的路由和策略；路由改动同步两份入口。根、前端和后端 AGENTS 与 README 属入口文件，无须另造专题 ID。

## 验证

实际检查 YAML、ID 唯一性、注册覆盖、相对链接、依赖环、路由引用、导航一致性、状态和修改范围。涉及路由时用有代表性的任务模拟风险扩展和去重。记录未完成的验证，按[验收规范](engineering/ACCEPTANCE.md)交付。
