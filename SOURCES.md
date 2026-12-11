# 内置订阅源

默认随包内置，检测时按开关状态参与拉取。

| 来源 | 地址 |
| --- | --- |
| Kort0881 · 俄罗斯 | https://raw.githubusercontent.com/kort0881/telegram-proxy-collector/main/proxy_ru.txt |
| Kort0881 · 欧洲 | https://raw.githubusercontent.com/kort0881/telegram-proxy-collector/main/proxy_eu.txt |
| SurfboardV2ray | https://raw.githubusercontent.com/Surfboardv2ray/TGProto/refs/heads/main/proxies-tested.txt |
| SoliSpirit | https://raw.githubusercontent.com/SoliSpirit/mtproto/master/all_proxies.txt |
| VestraNet | https://raw.githubusercontent.com/MustafaBaqer/VestraNet-Nodes/refs/heads/main/protocols/mtproto.txt |

## 拉取方式

- 直接 HTTPS GET 上述地址，不走镜像
- 响应体按行解析，同时含 `server=` 与 `port=` 的行视为一条节点
- `https://t.me/proxy?` 前缀统一转换为 `tg://proxy?`
- 单个源失败只跳过该源，不影响其他源
- 拉取完成后按 `server:port:secret` 去重

## 自定义源

在 App 的订阅页添加任意 http/https 链接，只要内容是每行一条带 `server=`、`port=` 的节点，就能被同一套逻辑识别，无需关心前缀格式。