# Venera Headless Mode

Windows 与 macOS 的 Compose 桌面程序保留了可脚本化的无界面模式。命令会复用与图形界面完全相同的
设置、SQLDelight 数据库、QuickJS 漫画源和 Ktor 网络层。

```shell
venera --headless <command> [arguments]
```

每条结构化结果都以 `[CLI PRINT]` 开头，后面是包含 `status`、`message` 和可选 `data` 的 JSON。
命令成功时退出码为 `0`，参数错误、执行失败或部分失败为 `1`。

## WebDAV 备份

先在图形界面的“设置 -> 备份与 WebDAV”保存服务器信息。

```shell
venera --headless webdav up
venera --headless webdav down
```

`up` 导出并上传当前备份。`down` 下载、校验并暂存备份，数据会在下次启动时恢复。

## 更新漫画源

```shell
venera --headless updatescript all
```

程序读取设置中的漫画源索引，只更新版本号更高的已安装漫画源。每个源都会输出一条进度记录，最后
输出 `total`、`updated` 与 `errors` 汇总。

## 检查关注更新

先在图形界面的“收藏 -> 关注更新”选择一个本地收藏夹。

```shell
venera --headless updatesubscribe
venera --headless updatesubscribe --update-comic-by-id-type <comicId> <sourceKey>
```

不带参数时检查整个关注收藏夹；带参数时只检查其中一本漫画。最终 `data` 包含 `checked`、`updated`
与 `errors`。
