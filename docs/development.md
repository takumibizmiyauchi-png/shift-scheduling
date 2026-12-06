# 開発者向けの詳細

README から分けた、起動方法・構成・画面一覧などの詳細です。

## 起動方法

```bash
# 開発用(H2)で起動
./mvnw spring-boot:run
```

- アプリ: http://localhost:8080
- H2コンソール: http://localhost:8080/h2-console(JDBC URL: `jdbc:h2:mem:shiftdb`)
- 開発用のデータはメモリ上にあり、アプリを止めると消えます。

開発用(dev)で起動すると、次のダミー従業員が登録されます(パスワードはすべて `password`)。

| 社員ID | 氏名 | 権限 | 備考 |
| :-- | :-- | :-- | :-- |
| A001 | 山田 太郎 | 管理者 | |
| S001 | 佐藤 花子 | 一般従業員 | |
| S002 | 鈴木 一郎 | 一般従業員 | |
| S099 | 高橋 次郎(無効) | 一般従業員 | 無効化済み(ログイン不可) |

テストの実行:

```bash
./mvnw test
```

## 本番用(PostgreSQL)

環境変数を設定して起動します。表は Flyway が作成し、起動時に Hibernate が定義との一致を検証します(`ddl-auto=validate`)。

```bash
export SPRING_PROFILES_ACTIVE=prod
export DATABASE_URL=jdbc:postgresql://localhost:5432/shiftdb
export DATABASE_USERNAME=...
export DATABASE_PASSWORD=...
./mvnw spring-boot:run
```

- 表の作成SQLは `src/main/resources/db/migration/V1__init.sql` です。
- 以後の表の変更は、`V1` を書き換えず `V2__…sql` を追加して差分を書きます。
- 開発用(H2)とテストは Flyway を使わず、Hibernate が表を作ります。`FlywayMigrationTest` が、SQL とエンティティの食い違いを検出します(PostgreSQL 互換モードの H2 での簡易確認で、本物の PostgreSQL での動作は未確認です)。

## パッケージ構成

機能ごとにパッケージを分けています(`shift.scheduling.shift_scheduling` 配下)。

| パッケージ | 担当機能 |
| :-- | :-- |
| `common` | 共通部品(設定、例外処理、日時ユーティリティ) |
| `auth` | F01 認証・ロックアウト |
| `employee` | F02 従業員管理 |
| `shifttype` | F03 勤務形態マスタ |
| `shift` | F04/F05 シフト作成・閲覧 |
| `timerecord` | F06/F13 打刻・打刻修正 |
| `attendance` | F07 勤務日報・承認、勤務時間の計算 |
| `report` | F08/F10/F14 月次集計・給与連携CSV・月次の締め |
| `leave` | F11 有給申請 |
| `event` | F12 スケジュール登録 |
| `audit` | F09 監査ログ |
| `setting` | 各種設定値と設定画面 |

## 画面一覧

全員: `/shifts` シフト閲覧(自分のカレンダー/全員の表をタブで切替)、`/clock` 出勤登録(状態に応じて出勤か退勤の1ボタン、スマホ対応)、`/attendances` 自分の勤務日報(差戻し理由の確認、コメントを付けた再提出、月の集計)、`/leaves` 有給申請、`/events` スケジュール(本日と今週の予定、月カレンダー。場所・メモ・種別を付けられ、公開範囲は本人のみ/全員。確定した月の自分のシフトも表示)、`/events/types` 予定の種別(全員共通の初期値+各自が自分用を追加・編集・無効化)。出勤中の `/clock` には本日の予定を表示

管理者:

| URL | 内容 |
| :-- | :-- |
| `/admin/employees` | 従業員の一覧・登録・編集・有効/無効・ロック解除 |
| `/admin/shift-types` | 勤務形態の一覧・登録・編集・並び替え・有効/無効 |
| `/admin/shifts` | シフト作成(月表)。勤務形態を選んで1回押す/複数選択でまとめて変更、Enter での切替、自動保存。「確定」で週ごとの休日チェック(警告のみ、確定は止めない) |
| `/admin/approvals` | 勤務実績の承認(月・状態で絞り込み、警告の無い日報の一括承認、1件ずつの承認・差戻し・承認取消) |
| `/admin/approvals/{id}/edit` | 打刻修正(元の打刻は残し、修正前後と理由を履歴に記録。修正後は再承認) |
| `/admin/reports` | 月次集計、給与連携CSV(UTF-8・BOM付き)、月次の締めと取消 |
| `/admin/leaves` | 有給の承認・却下(承認するとシフトと日報を自動作成) |
| `/admin/audit-logs` | 監査ログ |
| `/admin/settings` | 設定値の確認・変更(ロック回数、警告の基準など。変更は監査ログに記録)。割増率など一部の項目は「未実装」(保存のみ) |

## 運用方針

- 勤怠記録の保存期間は5年を想定しています。自動削除は実装していません。
- 給与連携CSVは標準形式(11列)のみです。給与ソフトごとの形式は、公式の取込仕様を確認してから追加できる設計(`CsvProfile`)です。

## 画面のスクリーンショット

[screenshots.md](screenshots.md) にまとめています。
