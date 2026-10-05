# 回滚到上传前的版本

上传前的 main 为 3.1.7，提交 `25b0c358854bcddf678facda97354283765d5b01`，保存在标签 `backup/pre-3.1.16-20261005`。本次使用普通追加提交，原版本历史保留。

另开工作区查看或构建旧版：

```sh
git fetch origin --tags
git worktree add ../auto-void-trading-3.1.7 backup/pre-3.1.16-20261005
```

需要将 main 的代码恢复到旧版时，在没有未提交改动的工作区执行：

```sh
git switch main
git pull --ff-only origin main
git restore --source=backup/pre-3.1.16-20261005 --staged --worktree -- .
git commit -m "Restore Auto Void Trading before 3.1.16"
git push origin main
```

这些命令保留历史并新增恢复提交，不恢复游戏存档或客户端配置。
