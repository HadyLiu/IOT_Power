---
name: iot-power-remote
description: >-
  Controls a running IOT_Power (DC3005U) desktop app through its loopback HTTP
  API: read status and samples, set voltage and current limit, turn output on
  or off. Use when the user mentions 远程控制, remote control, the local HTTP
  API, /api/status, /api/setpoint, /api/output, or asks to read, set, or switch
  the DC3005U / IOT Power supply from a script or agent.
---

# IOT_Power 远程控制

通过本机已打开的 IOT_Power 控制 DC3005U。只访问 `127.0.0.1` 上的 HTTP 接口，不直接打开 USB。

## 前置条件

1. IOT_Power 正在运行，电源设置里已勾选「启用本地 HTTP 接口」并点了确定。状态栏应显示「远程控制中」。
2. 接口默认关闭。未开启时让用户在界面里打开，不要在程序运行时改 `settings.json`（下次保存会盖掉）。
3. 程序未运行、且用户明确要求改配置时，才可改配置文件后让用户启动程序：
   - Linux：`~/.config/iot_power/settings.json`
   - Windows：`%APPDATA%\IOT_Power\settings.json`
   - 字段：`http_enabled`、`http_port`（默认 `17321`，须 ≥ 1024）、`http_token`（32 位十六进制）、`http_allow_output_on`（默认 `false`）

读取端口和 token 时不要把完整 token 写进回复：

```bash
eval "$(python3 -c '
import json, os, shlex
p = os.path.expanduser("~/.config/iot_power/settings.json")
s = json.load(open(p))
print("ENABLED=%s" % str(bool(s.get("http_enabled"))).lower())
print("PORT=%s" % s.get("http_port", 17321))
print("ALLOW_ON=%s" % str(bool(s.get("http_allow_output_on"))).lower())
print("TOKEN=%s" % shlex.quote(s.get("http_token", "")))
')"
```

Windows 用 `$env:APPDATA\IOT_Power\settings.json`。`ENABLED` 不是 `true` 时停止，请用户打开远程接口。

## 调用规则

- 基址只用 `http://127.0.0.1:$PORT`。`curl` 加 `--noproxy '*'`。不要加 `Origin`。
- 每个请求带 `Authorization: Bearer $TOKEN`（或 `X-Token`）。
- 先 `GET /api/status`，再写。一次只发一个写请求，收到响应后再发下一个。
- 电压单位是 V，限流单位是 A。JSON 字段是 `voltage` / `current`，不是 `volt` / `amp`。省略的字段保持设备当前设定。
- 设定必须落在响应里的 `safety` 内（默认 0.8~24 V、0.5~5.0 A）。超界会 400，且不会下发；不要用同一超界值重试。
- **只有用户明确要求开输出**时才 `POST /api/output {"on":true}`。`ALLOW_ON` 不是 `true` 时不要发，请用户勾选「允许远程打开输出」。远程开输出不弹确认框。
- 关输出随时可以发 `{"on":false}`。辅助功能运行中关输出等于急停（先停 AUX）。
- 没有修改安全边界的接口。AUX 运行、输出锁定、未连接时写设定会 409，把原因告诉用户，不要绕过。
- 写成功后再次 `GET /api/status`，用 `link`、`output`、`setpoint`、`reading` 汇报结果。

## 接口

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/status` | 连接、输出、设定、最新读数、安全边界 |
| GET | `/api/samples?n=100` | 最近 n 个样本，n 默认 100，最大 10000。`t` 是相对现在的秒（负数表示过去） |
| POST | `/api/setpoint` | `{"voltage":5.0,"current":1.0}`，可只给一个 |
| POST | `/api/output` | `{"on":false}` 或 `{"on":true}` |

`/api/status` 要点：`link` 为 `connected` 才能写；`output` 为 `on` / `off` / `on_unconfirmed` / `off_unconfirmed` / `unknown` / `n/a`；`aux` 非空表示辅助功能在跑；`reading` 可能为 null。

常见结果：

| 状态 | 含义 |
|---|---|
| 200 `{"result":"ok"}` | 设备已确认 |
| 200 `{"result":"unchanged"}` | 设定与当前相同，未下发 |
| 200 `{"result":"estop"}` | 关输出时 AUX 在跑，已急停 |
| 400 | 缺字段、JSON 非法，或超界（含 `field` `min` `max`） |
| 401 | token 缺失或错误 |
| 403 | Host/Origin 不合法，或未允许远程开输出 |
| 409 | 未连接、AUX 运行、输出锁定、设定未知，或被新命令取代 |
| 502 / 504 | 设备拒绝或 5 秒内没有确认。先读 status，最多再试一次 |

## 命令

```bash
curl --noproxy '*' -sS -H "Authorization: Bearer $TOKEN" \
  "http://127.0.0.1:$PORT/api/status"

curl --noproxy '*' -sS -H "Authorization: Bearer $TOKEN" \
  "http://127.0.0.1:$PORT/api/samples?n=5"

curl --noproxy '*' -sS -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"voltage":4.5}' \
  "http://127.0.0.1:$PORT/api/setpoint"

curl --noproxy '*' -sS -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"on":false}' \
  "http://127.0.0.1:$PORT/api/output"
```

无 token 时期望 `401`：

```bash
curl --noproxy '*' -sS -D - -o /dev/null \
  "http://127.0.0.1:$PORT/api/status"
```

完整步骤与预期见仓库 `Doc/用户手册.md` 的「远程控制测试命令」和 `Doc/测试用例.md` 同名一节。
