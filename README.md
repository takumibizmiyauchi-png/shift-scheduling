# shift-scheduling

Java と Spring Boot で作った、勤怠・シフト管理の Web アプリです。
シフト(予定)、打刻(実績)、勤務実績の承認、有給申請、スケジュールを1つのアプリで管理し、承認済みの実績を給与連携用の CSV に出力します。

ポートフォリオとして作成しています(実データは使わず、ダミー従業員のみ)。

## 設計資料

- [要件定義書](docs/requirements.md)
- [ER図(データベース設計)](docs/er-diagram.md)
- [画面遷移図](docs/screen-flow.md)

## 技術構成

| 区分 | 内容 |
| :-- | :-- |
| 言語 | Java 21 |
| フレームワーク | Spring Boot 4 / Spring Security / Spring Data JPA |
| 画面 | Thymeleaf(打刻・閲覧はスマホ対応) |
| DB | 開発:H2(メモリ上) / 本番:PostgreSQL |
| ビルド | Maven(Maven Wrapper 同梱) |

## 起動方法

```bash
# 開発用(H2)で起動
./mvnw spring-boot:run
```

- アプリ: http://localhost:8080
- H2コンソール: http://localhost:8080/h2-console(JDBC URL: `jdbc:h2:mem:shiftdb`)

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

本番用(PostgreSQL)で起動する場合は、環境変数を設定します。

```bash
export SPRING_PROFILES_ACTIVE=prod
export DATABASE_URL=jdbc:postgresql://localhost:5432/shiftdb
export DATABASE_USERNAME=...
export DATABASE_PASSWORD=...
./mvnw spring-boot:run
```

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
| `setting` | 各種設定値 |

## 画面(実装済み)

全員: `/shifts` シフト閲覧(自分のカレンダー/全員の表をタブで切替)、`/clock` 出勤登録(状態に応じて出勤か退勤の1ボタン、スマホ対応)、`/attendances` 自分の勤務日報(差戻し理由の確認、コメントを付けた再提出、月の集計)、`/leaves` 有給申請、`/events` スケジュール(月カレンダー。公開範囲は本人のみ/全員。確定した月の自分のシフトも表示)

管理者:

| URL | 内容 |
| :-- | :-- |
| `/admin/employees` | 従業員の一覧・登録・編集・有効/無効・ロック解除 |
| `/admin/shift-types` | 勤務形態の一覧・登録・編集・並び替え・有効/無効 |
| `/admin/shifts` | シフト作成(月表)。Enter で勤務形態を切替(Shift+Enter で逆順)、Tab で移動、切替ごとに自動保存。「確定」で週ごとの休日チェック(警告のみ、確定は止めない) |
| `/admin/approvals` | 勤務実績の承認(月・状態で絞り込み、警告の無い日報の一括承認、1件ずつの承認・差戻し・承認取消) |
| `/admin/approvals/{id}/edit` | 打刻修正(元の打刻は残し、修正前後と理由を履歴に記録。修正後は再承認) |
| `/admin/reports` | 月次集計、給与連携CSV(UTF-8・BOM付き)、月次の締めと取消 |
| `/admin/leaves` | 有給の承認・却下(承認するとシフトと日報を自動作成) |
| `/admin/audit-logs` | 監査ログ |

## 開発ステップ

1. 認証、権限、ロックアウト、監査ログ(完了)
2. 従業員と勤務形態のマスタ、シフト作成画面(完了)
3. シフト閲覧(自分/全員の切替)(完了)
4. 出勤登録の状態判定、スマホ表示(完了)
5. 勤務時間の計算とテスト、勤務日報の自動作成(完了)
6. 承認、差戻し、一括承認、承認取消(完了)
7. 月次集計、CSV出力、月次の締め(完了)
8. 有給申請、スケジュール登録、打刻修正(完了)
