# shift-scheduling

JavaとSpring Bootを使用して開発するシフト管理システム。従業員の勤務シフト作成・管理・確認を効率化するWebアプリケーション。

シフト(予定)、打刻(実績)、勤務実績の承認、スケジュールを1つのWebアプリで管理し、承認済みの実績を給与ソフトへ渡せる形で出力します。ポートフォリオとして作成しています(実データは使わず、ダミー従業員のみ)。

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

## 開発ステップ

1. 認証、権限、ロックアウト、監査ログ
2. 従業員と勤務形態のマスタ、シフト作成画面
3. シフト閲覧(自分/全員の切替)
4. 出勤登録の状態判定、スマホ表示
5. 勤務時間の計算とテスト、勤務日報の自動作成
6. 承認、差戻し、一括承認、承認取消
7. 月次集計、CSV出力、月次の締め
8. 有給申請、スケジュール登録、打刻修正
