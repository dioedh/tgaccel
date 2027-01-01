# 内置订阅源

默认随包内置，检测时按开关状态参与拉取。

| 来源 | 地址 |
| --- | --- |
| Kort0881 · 俄罗斯 | https://raw.githubusercontent.com/kort0881/telegram-proxy-collector/main/proxy_ru.txt |
| Kort0881 · 欧洲 | https://raw.githubusercontent.com/kort0881/telegram-proxy-collector/main/proxy_eu.txt |
| SurfboardV2ray | https://raw.githubusercontent.com/Surfboardv2ray/TGProto/refs/heads/main/proxies-tested.txt |
| SoliSpirit | https://raw.githubusercontent.com/SoliSpirit/mtproto/master/all_proxies.txt |
| VestraNet | https://raw.githubusercontent.com/MustafaBaqer/VestraNet-Nodes/refs/heads/main/protocols/mtproto.txt |
| 0xRadikal · top100 | https://raw.githubusercontent.com/0xRadikal/Free-Telegram-Proxy/main/top100.txt |
| 0xRadikal · fast | https://raw.githubusercontent.com/0xRadikal/Free-Telegram-Proxy/main/fast/tg.txt |
| 0xRadikal · stable | https://raw.githubusercontent.com/0xRadikal/Free-Telegram-Proxy/main/stable/tg.txt |
| 0xRadikal · verified | https://raw.githubusercontent.com/0xRadikal/Free-Telegram-Proxy/main/verified/tg.txt |
| 0xRadikal · faketls | https://raw.githubusercontent.com/0xRadikal/Free-Telegram-Proxy/main/faketls/tg.txt |
| Kort0881 · 亚洲 | https://raw.githubusercontent.com/kort0881/telegram-proxy-collector/main/proxy_asia.txt |
| Kort0881 · 美国 | https://raw.githubusercontent.com/kort0881/telegram-proxy-collector/main/proxy_us.txt |
| Kort0881 · 全量 | https://raw.githubusercontent.com/kort0881/telegram-proxy-collector/main/proxy_all_mtproto.txt |
| Kort0881 · 已验证 | https://raw.githubusercontent.com/kort0881/telegram-proxy-collector/main/verified/proxy_all_verified.txt |
| SoliSpirit · 已验证 | https://raw.githubusercontent.com/SoliSpirit/mtproto/master/verified.txt |
| 10ium 合集 | https://raw.githubusercontent.com/10ium/VpnClashFaCollector/main/sub/all/tg.txt |

## 拉取方式

- 直接 HTTPS GET 上述地址，不走镜像
- 响应体按行解析，同时含 `server=` 与 `port=` 的行视为一条节点
- `https://t.me/proxy?` 前缀统一转换为 `tg://proxy?`
- 单个源失败只跳过该源，不影响其他源
- 拉取完成后按 `server:port:secret` 去重

## 自定义源

在 App 的订阅页添加任意 http/https 链接，只要内容是每行一条带 `server=`、`port=` 的节点，就能被同一套逻辑识别，无需关心前缀格式。已进入内置清单的自定义链接不会重复计入额外源。
