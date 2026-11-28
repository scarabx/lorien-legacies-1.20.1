#!/bin/bash
# Installs this repository's pre-push hook, which starts this project's own tools/backup.sh after a push.
# .git/hooks is not tracked by git, so run this once per clone (and again after re-cloning).
set -eu
DIR="$(cd "$(dirname "$0")/.." && pwd)"
chmod +x "$DIR/tools/backup.sh"
cat > "$DIR/.git/hooks/pre-push" <<'EOF'
#!/bin/sh
# Back up automatically after a push (this project's own tools/backup.sh). Claude's own pushes set
# CLAUDE_COMMIT=1 and Claude runs the script by hand with a written changelog.
[ -n "$CLAUDE_COMMIT" ] && exit 0
cat > /dev/null
top="$(git rev-parse --show-toplevel)"
nohup "$top/tools/backup.sh" > /dev/null 2>&1 &
exit 0
EOF
chmod +x "$DIR/.git/hooks/pre-push"
echo "installed the pre-push hook for lorien-legacies-1.20.1"
