# 备份与恢复说明（Mac 本机回环部署）

## 1. 备份范围与频率

- 备份脚本：`deploy/backup.sh`，输出到 `~/.eldercare-demo/backups/YYYYMMDD-HHMMSS/`，保留最近 7 天。
- 内容：
  - `eldercare-mysql.sql`：`mysqldump --single-transaction` 全库逻辑备份，含业务表、租户/账号 RBAC 表（`sys_tenant`、`sys_account`）、审计日志（`sys_audit_log`）与 Erupt UPMS 表。
  - `eldercare-redis.rdb`：Redis RDB 快照（`BGSAVE` 后复制），包含最新血压缓存、预约幂等锁、IoT 心跳与 refresh token。
- 权限：备份文件 `0600`，不进仓、不上传外部存储。
- 建议：通过 `com.eldercare.backup` LaunchAgent 每日 03:10 执行（或纳入系统定时备份）。

## 2. 手动备份

```bash
bash ~/eldercare-saas-prototype/deploy/backup.sh
```

## 3. 恢复步骤

```bash
# 1) 停止业务服务（保留 MySQL/Redis 进程或一并停止）
launchctl bootout gui/$(id -u)/com.eldercare.backend 2>/dev/null || true
launchctl bootout gui/$(id -u)/com.eldercare.erupt 2>/dev/null || true
launchctl bootout gui/$(id -u)/com.eldercare.nginx 2>/dev/null || true

# 2) 恢复 MySQL（回环 3307，凭据来自 ~/.eldercare-demo/env）
set -a; source ~/.eldercare-demo/env; set +a
mysql -h127.0.0.1 -P"$MYSQL_PORT" -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" "$MYSQL_DB" \
  < ~/.eldercare-demo/backups/<时间戳>/eldercare-mysql.sql

# 3) 恢复 Redis（先停 Redis，替换 RDB 后重启）
redis-cli -h127.0.0.1 -p"$REDIS_PORT" SHUTDOWN NOSAVE || true
cp ~/.eldercare-demo/backups/<时间戳>/eldercare-redis.rdb ~/.eldercare-demo/redis/dump.rdb
# 由 launchd / deploy/supervisor.sh 自动拉起 redis

# 4) 拉起服务并验证
bash ~/eldercare-saas-prototype/deploy/status.sh
curl -sS http://127.0.0.1:18088/api/system/health
```

## 4. 恢复注意事项

- 生产级表结构由 `backend/src/main/resources/db/production.sql` 幂等创建；全新实例初始化顺序为 `schema.sql → data.sql → production.sql`，随后执行 `python3 deploy/init-erupt-accounts.py` 初始化 Erupt 后台账号。
- 恢复后如启用了租户停用/账号变更，Redis 中的 refresh token 与 MySQL 账号表需保持同一时间点；若只恢复 MySQL 而不恢复 Redis，可调用平台停用/启用或在 Redis 中清理 `eldercare:auth:refresh:*` 强制重新登录。
- `deploy/reset-demo-data.sh` 仅重置 `T-DEMO-001`（`is_demo=1`）演示数据，不会触碰真实租户；恢复演示基线时可直接运行该脚本。
