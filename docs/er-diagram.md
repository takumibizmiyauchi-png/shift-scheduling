# ER図(データベース設計)

[要件定義書](requirements.md) の「3. データ要件」をもとにしたテーブル設計です。
要件定義書の未決事項のうち、この資料に関わるものは決定済みです(末尾の「要件定義書からの変更(決定事項)」を参照)。

## 全体図

```mermaid
erDiagram
    employees ||--o{ shifts : "割り当てられる"
    shift_types ||--o{ shifts : "種類になる"
    employees ||--o{ time_records : "打刻する"
    shifts |o--o{ time_records : "予定と紐づく"
    employees ||--o{ daily_attendances : "勤務する"
    shifts |o--o| daily_attendances : "予定と紐づく"
    employees |o--o{ daily_attendances : "承認する"
    time_records |o--o{ time_record_edits : "修正される"
    daily_attendances ||--o{ time_record_edits : "修正履歴を持つ"
    employees ||--o{ time_record_edits : "修正する"
    employees ||--o{ leave_requests : "申請する"
    employees |o--o{ leave_requests : "承認する"
    employees ||--o{ events : "持つ"
    employees |o--o{ event_types : "自分用を持つ"
    event_types |o--o{ events : "種別"
    employees ||--o{ monthly_closings : "締める・取り消す"
    employees ||--o{ shift_confirmations : "確定する"

    employees {
        bigint id PK
        varchar employee_code UK "社員ID(ログインID)"
        varchar name "氏名"
        varchar password_hash "BCrypt"
        varchar role "ADMIN / STAFF"
        boolean enabled "有効フラグ(物理削除しない)"
        date hire_date "入社日"
        date retire_date "退職日(在籍中は空)"
        int display_order "シフト表の並び順"
        int failed_login_count "連続ログイン失敗回数"
        timestamp locked_until "ロック期限(解除で空)"
        timestamp created_at
        timestamp updated_at
    }

    shift_types {
        bigint id PK
        varchar name "通常・早番・遅番・夜勤・休日・有給"
        varchar category "WORK / DAY_OFF / PAID_LEAVE"
        time start_time "勤務以外は空"
        time end_time "開始以下なら翌日扱い(夜勤)"
        int break_minutes "休憩(分)"
        varchar color "シフト表の表示色"
        int display_order "Enterでの切替順"
        boolean active "無効化フラグ"
    }

    shifts {
        bigint id PK
        bigint employee_id FK
        date work_date "勤務開始日(従業員と組で一意)"
        bigint shift_type_id FK
        bigint updated_by FK "最終更新者"
        timestamp updated_at
    }

    time_records {
        bigint id PK
        bigint employee_id FK
        varchar record_type "CLOCK_IN / CLOCK_OUT"
        timestamp recorded_at "サーバー時刻"
        date work_date "勤務開始日(夜勤は出勤日)"
        bigint shift_id FK "シフト未登録なら空"
        timestamp created_at "追記のみ"
    }

    daily_attendances {
        bigint id PK
        bigint employee_id FK
        date work_date "勤務開始日(従業員と組で一意)"
        bigint shift_id FK "予定外出勤なら空"
        varchar status "DRAFT / PENDING / APPROVED / REJECTED"
        timestamp clock_in_at "確定した出勤時刻"
        timestamp clock_out_at "確定した退勤時刻"
        varchar snapshot_shift_name "確定時の勤務形態名"
        time snapshot_start_time "確定時の予定開始"
        time snapshot_end_time "確定時の予定終了"
        int snapshot_break_minutes "確定時の休憩"
        int work_minutes "総労働時間(分)"
        int scheduled_minutes "所定内(分)"
        int legal_overtime_minutes "法定内残業(分)"
        int overtime_minutes "時間外(分)"
        int late_night_minutes "深夜(分)"
        boolean unscheduled "予定外出勤"
        boolean paid_leave "有給の承認で自動作成した日報"
        varchar warnings "警告の種類(カンマ区切り)"
        bigint approved_by FK
        timestamp approved_at
        varchar reject_reason "差戻し理由"
        varchar resubmit_comment "再提出のコメント"
        bigint version "同時更新の検知"
    }

    time_record_edits {
        bigint id PK
        bigint daily_attendance_id FK
        bigint time_record_id FK "打刻漏れの追加なら空"
        varchar record_type "CLOCK_IN / CLOCK_OUT"
        timestamp before_at "修正前(漏れなら空)"
        timestamp after_at "修正後"
        varchar reason "修正理由"
        bigint edited_by FK
        timestamp edited_at "追記のみ"
    }

    leave_requests {
        bigint id PK
        bigint employee_id FK
        date start_date
        date end_date
        varchar leave_type "FULL / AM / PM"
        varchar status "PENDING / APPROVED / REJECTED"
        varchar comment "申請理由"
        varchar reject_reason "却下の理由"
        bigint approved_by FK
        timestamp approved_at
        timestamp created_at
    }

    events {
        bigint id PK
        bigint employee_id FK "予定の持ち主"
        bigint created_by FK "登録者(ADMINの代理登録あり)"
        timestamp start_at
        timestamp end_at
        varchar title
        varchar visibility "PRIVATE / PUBLIC"
        varchar location "場所(空可)"
        varchar memo "メモ(空可)"
        bigint event_type_id FK "種別(空可)"
    }

    event_types {
        bigint id PK
        bigint employee_id FK "空なら全員共通、あれば本人用"
        varchar name "種別の名前"
        varchar color "#rrggbb"
        int display_order
        boolean active "無効化(物理削除しない)"
    }

    monthly_closings {
        bigint id PK
        char target_month "YYYY-MM(取消後に締め直すと行が増える)"
        timestamp closed_at
        bigint closed_by FK
        timestamp reopened_at "取消日時(締め中は空)"
        bigint reopened_by FK "取消した人"
        varchar reopen_reason "取消理由(必須)"
    }

    shift_confirmations {
        char target_month PK "YYYY-MM"
        timestamp confirmed_at "最後に確定した日時"
        bigint confirmed_by FK
        boolean modified_after "確定後に変更あり(再確定が必要)"
        varchar holiday_warnings "確定時に出た休日不足の警告"
    }

    audit_logs {
        bigint id PK
        timestamp occurred_at
        varchar attempted_employee_code "存在しないIDも記録"
        varchar action "LOGIN / LOCK / UNLOCK / CLOCK / SHIFT_UPDATE / APPROVE など"
        varchar result "SUCCESS / FAILURE"
        varchar ip_address
        varchar user_agent
        varchar detail "対象IDなど(パスワードは記録しない)"
    }

    settings {
        varchar setting_key PK
        varchar setting_value
        varchar description
        timestamp updated_at
    }

    csv_columns {
        bigint id PK
        varchar profile "出力形式名(標準 / freeeなど)"
        varchar item_key "内部の項目名"
        varchar header_name "CSVの見出し"
        int column_order
    }
```

`audit_logs`・`settings`・`csv_columns` は、ほかのテーブルと外部キーでつなぎません(監査ログは存在しない社員IDも記録するため)。

日時(timestamp)はすべて日本時間(JST)で保存します。

## 設計上のポイント

### 一意制約

| テーブル | 一意になる組み合わせ | 理由 |
| :-- | :-- | :-- |
| employees | employee_code | ログインIDの重複防止 |
| shifts | employee_id + work_date | 1人1日1シフト |
| daily_attendances | employee_id + work_date | 1人1日1件の日報 |
| csv_columns | profile + item_key | 1形式内で項目の重複防止 |

### 夜勤と日付

- すべての勤務は **勤務開始日(work_date)** に紐づけます。夜勤 20:00〜翌5:00 は、20:00 の日付です。
- 退勤の打刻は、日付が変わっても「未退勤の直近の出勤」と同じ work_date で記録します。
- `shift_types` の終了時刻が開始時刻以下なら、翌日にまたがる勤務として扱います。

### 過去のデータを変えない仕組み

- **打刻(time_records)と監査ログ(audit_logs)は追記のみ**。アプリから更新・削除しません。
- 打刻修正は `time_record_edits` に修正前後を追記し、確定値は `daily_attendances` の `clock_in_at` / `clock_out_at` に反映します。元の打刻は残ります。
- `daily_attendances` は、確定時の勤務形態名・予定時刻・休憩を `snapshot_` 列にコピーします。勤務形態を後から編集しても、過去の日報は変わりません。
- 締め中(`reopened_at` が空の行がある)の月の日報は、更新を拒否します。

### 月次の締めと取消

- 締めると `monthly_closings` に行を追加します。取り消すと、その行に取消日時・取消した人・理由を書き込みます(行は消しません)。
- 取消後にもう一度締めると、新しい行を追加します。締めと取消の履歴がすべて残ります。
- 1つの月で「締め中」の行は1つだけです(アプリ側で確認します)。
- 締めと取消は、監査ログにも記録します。

### シフト確定時の休日チェック

シフト作成画面で月のシフトを「確定」するときに、従業員ごとに次の内容を確認します。

- 週ごとに、**勤務形態の種類が「休日」(DAY_OFF)のシフトが1日以上あるか**を数えます。
- 「有給」(PAID_LEAVE)と、シフトが未入力の日は、休日として数えません。
- 週は月曜始まりです。月をまたぐ週は、前後の月のシフトも合わせて判定します。
- 在籍期間外(入社前・退職後)の日は判定に含めません。
- 足りない週があれば「〇〇さん:11/3〜11/9 の週に休日がありません」のように一覧で警告します。警告を見たうえで、そのまま確定するか、戻って直すかを選べます(確定は止めません)。
- 確定後にシフトを変更すると `modified_after` を true にし、画面に「再確定が必要」と表示します。

法定休日(労働基準法上の休日)の判定と、法定休日の割増の計算は行いません。

### 状態の移り変わり(勤務日報)

```mermaid
stateDiagram-v2
    [*] --> DRAFT: 出勤打刻
    DRAFT --> PENDING: 退勤打刻(自動)
    PENDING --> APPROVED: 承認
    PENDING --> REJECTED: 差戻し(理由つき)
    REJECTED --> PENDING: 修正して再提出
    APPROVED --> PENDING: 承認取消
    [*] --> APPROVED: 有給の承認(自動作成)
```

### settings の初期値

| setting_key | 初期値 | 内容 |
| :-- | :-- | :-- |
| lockout.max_attempts | 5 | ロックまでの失敗回数 |
| lockout.duration_hours | 12 | ロック時間 |
| premium.overtime_rate | 1.25 | 時間外の割増率 |
| premium.late_night_rate | 1.25 | 深夜の割増率 |
| warning.schedule_diff_minutes | 30 | 予定との差の警告 |
| shift.week_start_day | MONDAY | 休日チェックの週の始まり |
| shift.min_days_off_per_week | 1 | 1週間に必要な休日の日数 |
| csv.allow_with_pending | false | 承認待ちが残る月のCSV出力 |
| csv.profile | standard | 使うCSV形式 |

## 要件定義書から補った点

| 補った点 | 理由 |
| :-- | :-- |
| `shift_types.category`(休日フラグの代わり) | 有給承認時にシフトを「有給」にするため、また休日チェックで有給を休日に数えないため、勤務・休日・有給を区別する |
| `daily_attendances.resubmit_comment` | 差戻し後に、従業員がコメントを付けて再提出する決定を残すため |
| `shift_confirmations` テーブル | シフト確定時の休日チェックと、確定後の変更を管理するため |
| `monthly_closings` の取消項目 | 月次の締めを取り消せるようにし、履歴を残すため |
| `time_records.work_date` | 夜勤の退勤を、日付が変わっても出勤日に紐づけるため |
| `daily_attendances.version` | 複数の管理者が同時に承認したときの上書きを防ぐため |
| `daily_attendances.warnings` | 一括承認の対象外を判定するため |
| `csv_columns` テーブル | 「項目名の対応表を設定として持つ」を表で管理するため |

## 要件定義書からの変更(決定事項)

| 変更 | 内容 |
| :-- | :-- |
| 法定休日を扱わない | シフト作成アプリのため、法定休日の判定・割増率・集計項目(法定休日労働)を持たない。CSVの「法定休日労働(分)」列は出力しない |
| 週1日の休日チェックを追加 | シフト確定時に、有給ではない休日が週1日以上あるかを確認し、無ければ警告する |
| 月次の締めの取消 | 管理者が理由を付けて取り消せる。履歴は残す |
| 差戻し後の修正 | 従業員はコメントを付けて再提出し、時刻の修正は管理者が行う |
| 初期値の確定 | 予定との差の警告は30分、承認待ちが残る月はCSVを出力しない、有給の種類は全日・午前・午後、週は月曜始まり |
