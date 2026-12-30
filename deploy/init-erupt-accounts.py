#!/usr/bin/env python3
"""erupt 管理后台账号初始化：改掉默认管理员密码（随机，仅存 0600 本地文件），
创建可公开的只读演示账号 demo 并绑定仅含业务档案查看权限的角色。
"""
import hashlib
import os
import secrets
import subprocess

HOME = os.path.expanduser("~")
ENV_FILE = os.path.join(HOME, ".eldercare-demo", "env")
CRED_FILE = os.path.join(HOME, ".eldercare-demo", "admin-credentials.txt")
DEMO_PASSWORD = "ElderDemo@2026"  # 可公开写 README 的演示只读账号密码
ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789!@#$%^&*"


def load_env():
    cfg = {}
    if os.path.exists(ENV_FILE):
        for line in open(ENV_FILE, encoding="utf-8"):
            line = line.strip()
            if line and not line.startswith("#") and "=" in line:
                k, v = line.split("=", 1)
                cfg[k] = v
    return cfg


def sql(cfg, query):
    env = os.environ.copy()
    env["MYSQL_PWD"] = cfg["MYSQL_PASSWORD"]
    cmd = ["mysql", "-h", "127.0.0.1", "-P", cfg["MYSQL_PORT"], "-u", cfg["MYSQL_USER"],
           "-N", "-B", cfg["MYSQL_DB"], "-e", query]
    return subprocess.check_output(cmd, env=env, text=True).strip()


def digest(password, salt):
    return hashlib.sha512((password + salt).encode("utf-8")).hexdigest()


def random_password():
    return "".join(secrets.choice(ALPHABET) for _ in range(24))


def main():
    cfg = load_env()
    row = sql(cfg, "SELECT password, salt, encrypt_type FROM e_upms_user WHERE account='erupt'")
    if not row:
        raise SystemExit("erupt admin row not found; start erupt once first")
    stored, salt, encrypt_type = row.split("\t")
    is_default = (digest("erupt", salt) == stored) or (digest("erupt", "") == stored)
    if is_default:
        new_password = cfg.get("ERUPT_ADMIN_PASSWORD") or random_password()
        new_salt = os.urandom(32).hex()
        sql(cfg, "UPDATE e_upms_user SET password='%s', salt='%s', encrypt_type='SHA512', "
                 "is_md5=1, is_admin=1, status=1 WHERE account='erupt'"
             % (digest(new_password, new_salt), new_salt))
        os.makedirs(os.path.dirname(CRED_FILE), exist_ok=True)
        with open(CRED_FILE, "a", encoding="utf-8") as f:
            f.write("erupt console admin account: erupt / " + new_password + "\n")
        os.chmod(CRED_FILE, 0o600)
        print("erupt default admin password rotated; credentials stored in 0600 local file")
    else:
        print("erupt admin password already customized; skipped")

    demo_salt = os.urandom(32).hex()
    existed = sql(cfg, "SELECT COUNT(*) FROM e_upms_user WHERE account='demo'")
    if existed == "0":
        sql(cfg, "INSERT INTO e_upms_user (account, name, password, salt, encrypt_type, is_md5, "
                 "is_admin, status, create_time, update_time) VALUES "
                 "('demo','演示只读账号','%s','%s','SHA512',1,0,1,NOW(),NOW())"
             % (digest(DEMO_PASSWORD, demo_salt), demo_salt))
    sql(cfg, "UPDATE e_upms_user SET status=1, is_admin=0 WHERE account='demo'")

    role = sql(cfg, "SELECT id FROM e_upms_role WHERE code='DEMO_READONLY'")
    if role == "":
        sql(cfg, "INSERT INTO e_upms_role (code, name, status, sort, create_time, update_time) "
                 "VALUES ('DEMO_READONLY','演示只读（仅业务档案查看）',1,99,NOW(),NOW())")
        role = sql(cfg, "SELECT id FROM e_upms_role WHERE code='DEMO_READONLY'")
    # 仅授权 Home(4) 与业务演示档案(901)，不含任何 ADD/EDIT/DELETE/EXPORT/系统管理菜单
    for menu_id in ("4", "901"):
        sql(cfg, "INSERT IGNORE INTO e_upms_role_menu (role_id, menu_id) VALUES (%s,%s)" % (role, menu_id))
    user_id = sql(cfg, "SELECT id FROM e_upms_user WHERE account='demo'")
    sql(cfg, "INSERT IGNORE INTO e_upms_user_role (user_id, role_id) VALUES (%s,%s)" % (user_id, role))
    print("demo readonly account + DEMO_READONLY role ready (menus: Home, ElderCareProfileErupt)")


if __name__ == "__main__":
    main()
