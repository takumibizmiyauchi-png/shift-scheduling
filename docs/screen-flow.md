# 画面遷移図

[要件定義書](requirements.md) の「2. 機能要件」をもとにした画面の構成と移り方です。
`/admin/**` は ADMIN のみが開けます。STAFF がURLを直接入力した場合は、アクセス拒否画面を表示します。

## 全体図

```mermaid
flowchart LR
    login["ログイン<br/>/login"]
    home["ホーム(メニュー)<br/>/home<br/>承認待ち・差戻しのバッジ"]
    denied["アクセス拒否<br/>403"]

    login -- 成功 --> home
    login -- 失敗・ロック中 --> login
    home -- ログアウト --> login

    subgraph staff["全員(STAFF・ADMIN)"]
        clock["出勤登録<br/>/clock<br/>スマホ対応"]
        shifts["シフト閲覧<br/>/shifts<br/>タブ:自分 / 全員"]
        myatt["自分の勤務日報<br/>/attendances<br/>状態・差戻し理由"]
        myattDetail["日報の詳細・再提出<br/>/attendances/{id}"]
        mysum["自分の月次集計<br/>/summary"]
        leaves["有給申請一覧<br/>/leaves"]
        leaveNew["有給申請<br/>/leaves/new"]
        events["スケジュール<br/>/events"]
        eventEdit["スケジュール登録・編集<br/>/events/new<br/>/events/{id}/edit"]
    end

    subgraph admin["管理者のみ(ADMIN・PC)"]
        shiftEdit["シフト作成<br/>/admin/shifts<br/>Tab・Enter操作"]
        approvals["勤務実績の承認<br/>/admin/approvals<br/>月・状態で絞り込み"]
        approvalDetail["日報の確認<br/>/admin/approvals/{id}<br/>承認・差戻し・承認取消"]
        recordEdit["打刻修正<br/>/admin/approvals/{id}/edit"]
        employees["従業員一覧<br/>/admin/employees<br/>ロック解除"]
        employeeEdit["従業員の登録・編集<br/>/admin/employees/new<br/>/admin/employees/{id}/edit"]
        shiftTypes["勤務形態一覧<br/>/admin/shift-types<br/>並び替え"]
        shiftTypeEdit["勤務形態の登録・編集<br/>/admin/shift-types/new<br/>/admin/shift-types/{id}/edit"]
        summary["月次集計<br/>/admin/summary<br/>未承認N件の表示"]
        leaveApprovals["有給の承認<br/>/admin/leaves"]
        auditLogs["監査ログ<br/>/admin/audit-logs"]
        settings["設定<br/>/admin/settings"]
    end

    home --> clock & shifts & myatt & mysum & leaves & events
    myatt --> myattDetail
    leaves --> leaveNew
    events --> eventEdit

    home --> shiftEdit & approvals & employees & shiftTypes & summary & leaveApprovals & auditLogs & settings
    approvals --> approvalDetail
    approvalDetail --> recordEdit
    recordEdit -- 保存後は再承認 --> approvalDetail
    shiftEdit -- 確定 --> holidayCheck{"週1日の休日が<br/>全員にあるか"}
    holidayCheck -- ある --> shiftEdit
    holidayCheck -- 足りない --> holidayWarn["休日不足の警告<br/>このまま確定 / 戻って修正"]
    holidayWarn --> shiftEdit
    employees --> employeeEdit
    shiftTypes --> shiftTypeEdit
    summary -- CSV出力 --> csv[["給与連携CSV<br/>ダウンロード"]]
    summary -- 月次の締め / 締めの取消 --> summary

    staff -. STAFFが管理者URLを直接入力 .-> denied
```

## 画面一覧

### 全員が使う画面

| 画面 | URL | 機能ID | 主な操作 |
| :-- | :-- | :-- | :-- |
| ログイン | `/login` | F01 | 社員IDとパスワードでログイン。失敗時は共通の文言、ロック中は「管理者に解除を依頼してください」 |
| ホーム | `/home` | ― | 権限に応じたメニュー。承認待ち・差戻しの件数をバッジで表示 |
| 出勤登録 | `/clock` | F06 | 状態に応じて「出勤」か「退勤」の1ボタンだけ表示。スマホで1画面に収める |
| シフト閲覧 | `/shifts?view=mine` / `/shifts?view=all` | F05 | タブで「自分(月カレンダー)」と「全員(表・読み取り専用)」を切り替え |
| 自分の勤務日報 | `/attendances` | F07 | 自分の日報の状態と差戻し理由を確認 |
| 日報の詳細・再提出 | `/attendances/{id}` | F07 | 差戻しへのコメントを付けて再提出(承認待ちへ戻す) |
| 自分の月次集計 | `/summary` | F08 | 承認済みの勤務時間の内訳を月ごとに確認 |
| 有給申請一覧・申請 | `/leaves`、`/leaves/new` | F11 | 日付と種別を申請し、結果を確認 |
| スケジュール | `/events`、`/events/new`、`/events/{id}/edit` | F12 | 予定の登録・編集。公開範囲は本人のみ / 全員 |

### 管理者だけが使う画面(PC)

| 画面 | URL | 機能ID | 主な操作 |
| :-- | :-- | :-- | :-- |
| シフト作成 | `/admin/shifts` | F04 | 従業員×日付の月表。Tab / Shift+Tab で移動、Enter / Shift+Enter で勤務形態を切替、変更のたびに自動保存。「確定」で週1日の休日をチェックし、不足があれば警告 |
| 勤務実績の承認 | `/admin/approvals` | F07 | 月と状態で絞り込み、警告の無い日報を一括承認 |
| 日報の確認 | `/admin/approvals/{id}` | F07 | 予定・打刻・勤務時間・警告を確認し、承認 / 差戻し / 承認取消 |
| 打刻修正 | `/admin/approvals/{id}/edit` | F13 | 修正後の時刻と理由を入力。保存後は承認待ちに戻る |
| 従業員一覧・登録・編集 | `/admin/employees`、`.../new`、`.../{id}/edit` | F02、F01 | 登録・編集・無効化・ロック解除 |
| 勤務形態一覧・登録・編集 | `/admin/shift-types`、`.../new`、`.../{id}/edit` | F03 | 追加・編集・並び替え・無効化 |
| 月次集計 | `/admin/summary` | F08、F10、F14 | 全員分の集計、CSV出力、月次の締め、締めの取消(理由必須・確認ダイアログあり) |
| 有給の承認 | `/admin/leaves` | F11 | 承認 / 却下。承認するとシフトと日報を自動作成 |
| 監査ログ | `/admin/audit-logs` | F09 | 期間・社員ID・操作種別で絞り込み |
| 設定 | `/admin/settings` | ― | 割増率、ロックアウト、警告の閾値、CSV形式 |

## 出勤登録画面のボタンの切り替わり

```mermaid
stateDiagram-v2
    state "未出勤" as NotClockedIn
    state "出勤済み(未退勤)" as ClockedIn
    state "退勤済み" as ClockedOut

    [*] --> NotClockedIn
    NotClockedIn --> ClockedIn: 「出勤」を押す
    ClockedIn --> ClockedOut: 「退勤」を押す(日報を承認待ちで作成)
    ClockedOut --> [*]

    note right of NotClockedIn: 「出勤」ボタンだけ表示(シフトが無い日も表示し、予定外出勤として記録)
    note right of ClockedIn: 「退勤」ボタンだけ表示(夜勤は日付が変わっても表示)
    note right of ClockedOut: 「本日の打刻は完了」と表示
```

ボタンを押した時点で、サーバー側で状態を判定し直し、二重押しなどの不正な打刻は拒否します。

## 要件定義書から補った点・決定事項

| 項目 | 内容 |
| :-- | :-- |
| ホーム画面 | ログイン後の入口として追加。スマホでは「出勤登録」を一番上に置く |
| 差戻し後の「修正」 | 打刻修正は ADMIN のみのため、STAFF はコメントを付けて再提出し、時刻の修正は ADMIN が行う(決定) |
| シフトの確定 | シフト作成画面に「確定」ボタンを追加。有給ではない休日が週1日以上ない従業員がいれば警告する。確定後に変更すると「再確定が必要」と表示(決定) |
| 月次の締めの取消 | 月次集計画面から、理由を付けて取り消せる(決定) |
| 法定休日 | 扱わない(決定) |
| 設定画面 | 割増率などを「設定として持つ」ための画面として追加 |
