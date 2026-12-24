# AGENTS.md — AI 协作约定

本文件约束在此仓库工作的 AI 助手。人也要按同样流程操作，否则这些约定没有意义。

## 两条规则

1. **提交信息必须给英文原文与中文释义，用户确认后才能提交。**
2. **不得为了绕过本约定使用 `--no-verify`、修改 hook 或强制推送。**

## 提交流程

### 起草

先读取 `CONTRIBUTING.md` 的 Commit messages 部分，按其中的规则起草，然后按以下结构回复：

```text
拟提交 1/1
仓库     HawkonS/PinShift
分支     main
文件     README.md (+2 −2)、app/... (+10 −3)
英文     docs(repo): standardize README and CONTRIBUTING structure
中文     把 README 与 CONTRIBUTING 的结构规范化
         docs＝只改文档；repo＝仓库级配置与文档；standardize＝按统一标准做规范化
状态     尚未提交。回复「可以」「提交」或提出修改意见。
```

- 文件清单带增删行数；英文标题是唯一提交标题，不写正文、footer 或第二个 `-m`。
- 标题规则以 [CONTRIBUTING.md](./CONTRIBUTING.md#commit-messages) 为准：`type(scope): summary`，全英文、必填 scope、小写祈使动词、单行、≤72 字符、无句号、无 emoji。
- 回复涉及的提交信息要附上本文件链接，并重复英文与中文。

### 确认

- 用户回「可以」「提交」→ 执行本地 `git commit`，并报告提交结果。
- 用户要求修改 → 产出新的英文标题并重新翻译，按起草格式完整重发，再次等待确认。

### 提交后报告

```text
已提交
提交     <short sha>
仓库     HawkonS/PinShift
分支     main
英文     feat(app): add manual coordinate entry
中文     新增手动坐标输入
         feat＝新增用户可用功能；app＝应用行为与界面；add＝新增
状态     本地提交完成
```

## 开发与验证

- 在改动前阅读相关代码、`docs/ARCHITECTURE.md` 与 `CONTRIBUTING.md`。
- 其他项目只作行为参考，不复制其源码、布局、资源或二进制；引入新依赖时确认许可证与 AGPL-3.0-only 兼容。
- 常用检查：`./gradlew --no-daemon --no-configuration-cache :core:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease`。设备行为按 `CONTRIBUTING.md` 手动验证并报告未能执行的检查。
- 不提交 `keystore.properties`、签名文件、`local.properties`、AK、生成的 APK、日志或本机数据。

## 生效手段

```bash
git config core.hooksPath .githooks
```

- `.githooks/commit-msg` 校验标题格式、长度、单行与结尾标点。

这个 hook 是减速带，不是安全边界；真正的约束是上面的约定与人的 review。
