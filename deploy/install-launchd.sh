#!/bin/bash
# 生成并加载 6 个 launchd LaunchAgent（KeepAlive + RunAtLoad，重启自恢复）
set -euo pipefail
REPO="$HOME/eldercare-saas-prototype"
DEMO="$HOME/.eldercare-demo"
AGENTS="$HOME/Library/LaunchAgents"
mkdir -p "$AGENTS" "$DEMO/logs"

for SVC in mysql redis backend erupt iot nginx; do
  LABEL="com.eldercare.${SVC}"
  PLIST="$AGENTS/${LABEL}.plist"
  cat > "$PLIST" <<EOF
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
  <key>Label</key><string>${LABEL}</string>
  <key>ProgramArguments</key>
  <array><string>/bin/bash</string><string>${REPO}/deploy/start-service.sh</string><string>${SVC}</string></array>
  <key>RunAtLoad</key><true/>
  <key>KeepAlive</key><true/>
  <key>WorkingDirectory</key><string>${DEMO}</string>
  <key>StandardOutPath</key><string>${DEMO}/logs/${SVC}.out.log</string>
  <key>StandardErrorPath</key><string>${DEMO}/logs/${SVC}.err.log</string>
  <key>EnvironmentVariables</key>
  <dict><key>PATH</key><string>/opt/homebrew/bin:/usr/local/bin:/usr/bin:/bin</string></dict>
</dict>
</plist>
EOF
  launchctl bootout "gui/$(id -u)/${LABEL}" 2>/dev/null || true
  launchctl bootstrap "gui/$(id -u)" "$PLIST" 2>/dev/null || launchctl load -w "$PLIST"
  echo "loaded: ${LABEL}"
done

# 演示数据定时重置（每 6 小时，仅清 T-DEMO-001）
cp "$REPO/deploy/launchd/com.eldercare.reset-demo.plist" "$AGENTS/com.eldercare.reset-demo.plist"
launchctl bootout "gui/$(id -u)/com.eldercare.reset-demo" 2>/dev/null || true
launchctl bootstrap "gui/$(id -u)" "$AGENTS/com.eldercare.reset-demo.plist" 2>/dev/null || launchctl load -w "$AGENTS/com.eldercare.reset-demo.plist" 2>/dev/null || true
echo "installed: com.eldercare.reset-demo (plist ready)"
