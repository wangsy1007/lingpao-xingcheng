# 零跑行程

从 Home Assistant 的自定义集成「零跑汽车 / leapmotor」读取 Leapmotor A10 的行程。Android 应用直接请求 Home Assistant，地址和长期访问令牌在手机设置里填写，令牌只存在这台手机上。仓库里另有一个可选的 FastAPI 后端，应用默认不用它。

集成版本按清单对应 v0.3.8。官方云端 `drivingRecordList` 是空的，行程是集成自己记的。

## 用到的实体

| 实体 | 用途 |
|---|---|
| `sensor.ling_pao_a10_172743_xing_cheng_tong_ji` | 今日 / 近7天 / 近30天 / 累计，以及最多 10 段「最近行程」 |
| `sensor.ling_pao_a10_172743_zui_jin_xing_cheng` | 最近一段的电量、平均速度、起终点坐标、里程口径 |
| `sensor.ling_pao_a10_172743_xing_cheng_gui_ji` | 只含最近一段的轨迹。点是 `[纬度, 经度, 速度 km/h, Unix 秒, 电量]`，坐标系 WGS-84 |

界面上要记住三件事：

- 列表最多大约 10 段。累计次数更大时，更早的行程不会出现在这个实体上。
- 轨迹只属于最近一段。更早的行程只有列表字段。
- 没有街道地址，只有坐标。里程若来自总里程差分，是整数公里，误差大约 ±1 km。
- 零点之后「今日」会变成 0，最近一段行程仍可能是昨天的。首页会标明这种情况，不会把昨天的记录藏起来。

## 可选后端

手机默认不走这里。只有当你希望令牌留在服务器、而不是写进手机时，才需要运行这个服务。

环境变量：

| 变量 | 作用 |
|---|---|
| `HA_BASE_URL` | Home Assistant 地址，默认 `http://47.93.99.2:8123` |
| `HA_LONG_LIVED_TOKEN` | 长期访问令牌。只在运行时提供，不要写进仓库 |
| `BIND_HOST` | 监听地址，默认 `0.0.0.0` |
| `BIND_PORT` | 监听端口，默认 `8080` |

本地运行：

```bash
cd backend
python3 -m venv .venv
source .venv/bin/activate
pip install -r requirements.txt
export HA_BASE_URL=http://47.93.99.2:8123
export HA_LONG_LIVED_TOKEN=        # 换成你自己的令牌，不要提交
export BIND_HOST=0.0.0.0
export BIND_PORT=8080
python -m app.main
```

不连 Home Assistant、用夹具看接口形状：

```bash
cd backend
export HA_FIXTURE_FILE=tests/fixtures/midnight_rollover.json
python -m app.main
```

测试（不访问真车、不访问 Home Assistant）：

```bash
cd backend
pip install -r requirements-dev.txt
python -m pytest
```

### 接口

时间是 `+08:00` 的 ISO-8601。

| 方法 | 路径 | 内容 |
|---|---|---|
| GET | `/api/health` | 后端是否在听 |
| GET | `/api/summary` | 今日 / 近7天 / 近30天 / 累计，以及零点清零说明 |
| GET | `/api/trips` | 最近行程列表 |
| GET | `/api/trips/latest` | 最近一段的完整字段 |
| GET | `/api/trips/latest/track` | 最近一段轨迹 |
| GET | `/api/trips/{id}` | 点开某一段。更早的行程没有轨迹 |

查询参数 `refresh=true` 会跳过大约 15 秒的缓存。

字段对应：

| Home Assistant | JSON |
|---|---|
| `今日` / `近7天` / `近30天` / `累计` 的 `count` `km` `kwh` `kwh_per_100km` | `periods[]` |
| `最近行程[].started_at`（Unix 秒） | `trips[].started_at` |
| `开始` / `结束` | `started_at` / `ended_at` |
| `里程_km` `时长_分钟` `耗电_kwh` `百公里能耗_kwh` | `distance_km` `duration_min` `energy_kwh` `efficiency_kwh_per_100km` |
| `平均速度_kmh` `起始电量_%` `结束电量_%` `轨迹点数` | `avg_speed_kmh` `start_soc_percent` `end_soc_percent` `point_count` |
| `里程口径` | `distance_source_label`（总里程差分记为 `odo`） |
| `起点` / `终点` | `start_lat` `start_lon` / `end_lat` `end_lon` |
| `points` 五元组 | `points[].lat` `lon` `speed_kmh` `recorded_at` `soc_percent` |

`累计` 在 v0.3.8 里只有 `count` 和 `km`。没有的能耗字段会是 `null`，不会补一个假的 0。

### Docker

在要部署的 Linux 机器上自己构建，不要把令牌写进镜像：

```bash
cp .env.example .env
# 编辑 .env，只在本机填入 HA_LONG_LIVED_TOKEN
docker compose up --build -d
```

服务监听 `8080`。`.env` 已在 `.gitignore` 里。

## Android

应用名是「零跑行程」。首页是四个时段和最近行程列表；点进去看详情。每一段有轨迹的行程都会用 WebView 里的 Leaflet 画在 OpenStreetMap 上，不需要地图密钥。补记、轨迹已清理或点数不足的行程只显示统计，并说明没有路径。零点之后今日里程变成 0 时，昨天的行程仍留在列表里，并有一行说明。

时段统计来自行程统计实体的 REST 接口。行程列表和每一段的轨迹走 Home Assistant WebSocket：地址由设置里的 `http(s)://主机:端口` 换成 `ws(s)://主机:端口/api/websocket`，用同一枚长期访问令牌登录，再调用 `leapmotor/trips/list` 和 `leapmotor/trips/track`。

打开右上角设置：

- 地址默认是 `http://47.93.99.2:8123`，可以改成你的 NAS。不要在末尾加 `/api`。
- 长期访问令牌填在同一页。它用 EncryptedSharedPreferences 存在本机，不会写进源码、资源、Gradle 或日志。留空表示不修改已保存的令牌。
- 还没填令牌或地址时，首页会提示去设置，不会闪退。

Home Assistant 是 HTTP，应用允许明文访问你填写的地址。

构建调试包：

```bash
cd android
# 若 local.properties 不存在，写上 Android SDK 路径，例如：
# echo "sdk.dir=$ANDROID_HOME" > local.properties
./gradlew assembleDebug
```

产物：

`android/app/build/outputs/apk/debug/lingpao-xingcheng-debug.apk`

同一份也放在 `dist/lingpao-xingcheng-debug.apk`。

安装：

```bash
adb install -r android/app/build/outputs/apk/debug/lingpao-xingcheng-debug.apk
adb shell am start -n app.lingpao.xingcheng/.MainActivity
```

手机要能访问上面的 Home Assistant 地址。

### 蓝牙数字钥匙（暂不可用）

设置页可进入「蓝牙数字钥匙」向导：车主确认、车机「允许App蓝牙解闭锁」、蓝牙/通知权限、电池优化说明、风险确认。近场解锁开关默认关闭；打开后只会显示前台提示，不会扫描或解闭锁。手动上锁/解锁按钮会明确返回「暂不可用」。

公开资料（车机设置说明、官方 App 数字钥匙步骤、以及 AGPL 的 Home Assistant `leapmotor` 集成文档）只覆盖云端与车机开关，**没有**可用的 BLE 线级握手说明。因此本应用不会编造 GATT UUID、挑战应答或解闭锁报文，也不会复制未授权的第三方实现。

当前缺失、导致无法完成真解闭锁的公开协议要点：

1. 车端数字钥匙的 BLE 广播身份（扫描过滤条件）
2. GATT 服务与特征 UUID，以及读写/通知用法
3. 手机端密钥或证书如何从零跑中国区云端签发到本机
4. 挑战应答或会话认证的字节格式
5. 上锁 / 解锁命令帧与结果确认方式

相关偏好存在本机加密存储，不含任何编造的密钥材料。

## 令牌

应用里的令牌只保存在手机的加密存储中。可选后端如果要跑，`HA_LONG_LIVED_TOKEN` 只放在运行环境或本机 `.env` 里。示例文件里这个值是空的。不要把真令牌写进源码、夹具、日志或 README。
