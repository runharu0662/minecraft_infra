# サーバー移行とCI/CD

通常のpush/PRは設定検証・テスト・ランキングModのビルドだけを行います。
稼働サーバーへの自動反映・自動再起動はありません。

## 管理するもの

- Compose、本番用RCON秘密ファイルの参照、The Hordesの除外設定
- `modpack/server/balance-20261102.json` と設定適用スクリプト
- ランキングMod 1.2.0のソース・テスト・Gradleラッパー
- `runtime-settings.json`：2026-11-29に取得した公開可能なserver.propertiesの項目
- `runtime-mod-inventory.json`：同日時点の実Mod一覧とSHA-256

`runtime-settings.json` の現在の難易度は `easy` です。移行準備で値を変更していません。
ランクModの過去のインストール済みJARハッシュとCIの新規ビルドは、ZIPの時刻等で異なる可能性があります。
CI成果物の完全性は、各リリースの `RELEASE-MANIFEST.json` で確認します。

ワールド、プレイヤーデータ、個人UUIDの実データ、`.env`、RCONパスワード、SSH鍵、
Modpack ZIP・ダウンロードキャッシュ・バックアップはGitにもActions成果物にも含めません。
既存ModのJARをGitHubへ再配布せず、固定済み定義と非公開の元アーカイブを移行に使います。

## CI

`Validate and build` は次を確認します。

1. 実データ・秘密情報・生成物の誤追跡、JSON、シェル構文、ワールドと除外設定。
2. 既存Pythonテスト（合成ワールドのみ使用）。
3. 合成Tailscale IPと `.env.example` によるCompose検証（コンテナを起動しない）。
4. Java 17でランキングModのJUnitテストとForgeビルド。

PRのコードを扱うCIには、本番秘密情報やDockerソケットを与えません。
GitHub ActionsはコミットSHAに固定し、権限は `contents: read` です。

## 手動リリースと任意の転送

mainにマージ後、Actionsの `Prepare migration release` を手動実行します。
既定の `stage_to_server=false` は、検証・Modビルド・リリースアーカイブ作成だけを行います。
成果物の保存期間は14日です。ワールドのバックアップ保存先としては使いません。

転送も準備する場合は、GitHub Environment `migration` に次を設定します。

| 種別 | 名前 | 用途 |
|---|---|---|
| Secret | TS_OAUTH_CLIENT_ID / TS_OAUTH_SECRET | 一時Actions端末のTailscale認証 |
| Secret | DEPLOY_SSH_KEY | 専用転送ユーザーのSSH秘密鍵 |
| Secret | DEPLOY_KNOWN_HOSTS | 別経路で照合済みの接続先SSHホスト鍵 |
| Variable | DEPLOY_HOST | 移行先のTailscale IPまたはMagicDNS名 |
| Variable | DEPLOY_USER | sudo・Docker権限のない専用転送ユーザー |
| Variable | DEPLOY_ROOT | `/home/USER/minecraft-releases` |

移行先にこのディレクトリを事前作成し、転送ユーザーだけが書き込めるようにします。
Tailscaleの `tag:ci-minecraft` に、移行先のSSHだけを許可します。タグの所有権とOAuth権限も設定します。
現状の対話ログイン用SSH checkルールだけでは無人CIは動かないため、
専用タグ・接続先・ユーザーを限定した許可と、SSH公開鍵の配備を別途行います。
Environmentのmain限定ルールと承認者は、GitHubプランで利用可能な範囲で設定してください。
接続先と認証情報が未設定の間も、転送をOFFにした成果物作成は実行できます。

`stage_to_server=true` は新規の `COMMIT-RUN-ATTEMPT` ディレクトリへアーカイブを転送して
SHA-256だけを照合します。展開・既存ファイル上書き・稼働設定変更・再起動は実施しません。
同じパスへの上書き、ホスト鍵の自動受諾、公開RCON経由の操作もありません。

## 移行先の準備と切替

1. リリースを確認して**新しい専用ディレクトリ**へ展開する。現行VPSへそのまま展開しない。
2. Docker Composeは `!override` 対応版（2.24.4以上）を使う。
3. `.env.example` を移行先の非公開 `.env` にコピーし、接続先Tailscale IPv4を `TAILSCALE_IP` に設定する。
   `COMPOSE_FILE=compose.yaml:compose.prod.yaml:compose.monitor.yaml` を設定するか、`scripts/compose-vps.sh` を使う。
4. `.env` の固定イメージ・Forge版・ワールド名・元アーカイブ検証ハッシュを照合する。
5. 非公開経路で元Modpack ZIP、downloads、設定と**ワールドを含むdata全体**を転送する。
   元ワールド・playerdata・level.datを初期化しない。server.propertiesにはRCON秘密値が含まれるため公開しない。
6. `secrets/rcon_password` を非公開で配備する。Pi監視を維持する場合は既存値と整合させる。
7. 必要ならビルド済みランキングJARを、停止中の移行先data/modsに1本だけ配置する。
8. 事前の読み取り用コピーで検証する場合も、認証済みの同じワールドを同時に書き込ませない。
   コピー元でプレイが続いている間のrsyncコピーは最終バックアップと見なさない。
9. 切替時だけ短い保存・正常停止の時間を取り、全dataの最終差分とハッシュを確認する。
   この作業は今回のCI/CD準備には含まず、改めてプレイヤーと調整する。
10. 移行先起動後に接続・保存・再ログイン・RCON・Pi監視を確認し、DNS等を切り替える。
    旧VPSは停止状態で保持し、両方を同時に本番運用しない。

RCON 25575はTailscale IPのみへのbindを維持します。移行先で旧IPを流用しないでください。
現行VPSのComposeファイルと `.env` は今回変更しません。
本番反映の自動化は、移行先とバックアップ・承認・切替方針が確定してから追加します。
