# Google Play ストア掲載情報（photorover）

Google Play Console の「オープンテスト」または「クローズドテスト（公開Googleグループ利用）」へそのままコピー＆ペーストできるテキストです。

---

## 日本語（ja-JP）

### アプリ名（上限 30文字／現在 10文字）
```
photorover
```

### 簡単な説明（上限 80文字／現在 35文字）
```
速度連動・連続撮影とGPS・センサーEXIF記録に対応した静止画カメラ
```

### 詳しい説明（上限 4,000文字）
```
photorover は、連続撮影・速度連動撮影と、GPS・端末センサー情報のEXIF記録に対応した静止画専用カメラアプリです。

【主な機能】
・3つの撮影モード
  - 単写：1枚ずつ高解像度で撮影
  - 連続：60fps から 10秒間隔まで設定可能なインターバル撮影（最大動作時間の自動停止タイマー付き）
  - 速度連動：加速度センサーで推定した移動速度に応じて撮影間隔を自動切り替え（初期設定：停止 0.5km/hまで／低速歩行 4km/hまで／早歩・走行 10km/hまで／10km/h以上は高速連写）

・マニュアルカメラ制御
  - シャッター速度（初期設定：固定 1/500秒）
  - ISO感度・露出補正（EV）
  - フォーカス制御（初期設定：MF・無限遠、AF切り替えおよびタップAF対応）
  - ホワイトバランス（自動／現在値固定／プリセット）
  - 縦向き固定・横向き固定の切り替え、グリッド表示

・センサー・GPS情報の記録
  - 撮影した静止画の上部黒帯に、撮影時刻（ミリ秒）・撮影モード・露出情報・GPS座標・方位・傾き・加速度・推定速度・気圧・照度などのテレメトリー情報を印字（英語ASCII表記）
  - 標準EXIFおよびXMP・UserComment領域へメタデータを保存
  - 撮影済み画像の確認、EXIF詳細表示、CSVログ保存、個別画像の共有に対応

【プライバシーとデータ保存】
・撮影画像や位置情報、センサーデータは端末内にのみ保存されます。
・インターネット通信権限を使用しないため、外部サーバーへの自動送信・収集は行われません。
・広告SDKや解析ツールは含まれていません。
```

### リリースノート（バージョン 2.1 / versionCode 3）
```
photorover v2.1 テスト版を公開しました。
・アプリ名とアプリアイコンを photorover に刷新しました。
・速度連動モードの初期しきい値を「停止 0.5km/hまで / 低速歩行 4km/hまで / 早歩・走行 10km/hまで」に調整しました。
・初期フォーカスを MF（無限遠）、初期シャッター速度を固定 1/500秒 に設定しました。
・GPS・センサー情報のEXIF/XMP記録および上部テレメトリー表示に対応しています。
```

---

## English（en-US / 任意）

### App name (10 / 30 chars)
```
photorover
```

### Short description (79 / 80 chars)
```
Still camera with speed-triggered burst, manual controls, and GPS EXIF logging.
```

### Full description
```
photorover is a still-photo camera app supporting interval shooting, accelerometer-based speed-triggered capture, manual exposure controls, and on-device GPS and sensor EXIF logging.

Key Features:
- Shooting modes: Single shot, Interval (60fps to 10s with optional auto-stop timer), and Speed-Trigger mode driven by accelerometer velocity estimation.
- Default speed zones: Standby up to 0.5 km/h, Slow Walk up to 4 km/h, Brisk Walk/Run up to 10 km/h, and High Speed above 10 km/h (fully customizable).
- Manual camera controls: Shutter speed (default 1/500s manual), ISO, EV compensation, Focus (default MF infinity, AF toggle with tap-to-focus), and White Balance.
- Comprehensive telemetry: Stamps UTC/local timestamp with milliseconds, GPS coordinates, accuracy, heading, tilt, acceleration, speed, barometer, and ambient light onto a black top margin (ASCII) while embedding EXIF, XMP, and UserComment metadata.
- Built-in EXIF inspector with CSV export and user-initiated photo sharing.

Privacy:
All photos, GPS data, and sensor readings remain strictly on your device. This app does not request internet permission, contains no ads or analytics, and does not upload data to external servers.
```
