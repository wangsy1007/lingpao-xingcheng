# 零跑行程

从 Home Assistant 的自定义集成「零跑汽车 / leapmotor」读取 Leapmotor A10 的行程，经这个后端交给 Android 客户端。手机只访问后端，不会保存 Home Assistant 长期访问令牌。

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

## 后端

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

应用名是「零跑行程」。首页是四个时段和最近行程列表；点进去看详情。最近一段会多显示电量、平均速度、轨迹点数，并用 WebView 里的 Leaflet 画在 OpenStreetMap 上，不需要地图密钥。更早的行程会写明只有最近一段有轨迹。

默认后端地址是 `http://141.147.168.146:8080`。打开右上角设置可以改。填服务根地址，不要带 `/api`，也不要填 Home Assistant 的地址或令牌。

模拟器访问电脑上的后端时，把地址改成 `http://10.0.2.2:8080`。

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

手机和后端要在能互通的网络里。后端用的是 HTTP，应用允许明文流量。

## 令牌

`HA_LONG_LIVED_TOKEN` 只放在运行后端的环境变量或本机 `.env` 里。示例文件里这个值是空的。不要把它写进源码、夹具、日志或 README。
