#!/bin/bash
root=$1; port=$2; shift 2
mkdir -p "$root"/{home,agent,data,demo}
if [ ! -e "$root/agent/models.json" ]; then
cat > "$root/agent/models.json" <<EOF
{"providers":{"stub":{"name":"Stub","baseUrl":"http://127.0.0.1:$port/v1","api":"openai-completions","apiKey":"none","models":[{"id":"stub-1"},{"id":"stub-2"}]}}}
EOF
echo '{}' > "$root/agent/auth.json"
echo '{"defaultProvider":"stub","defaultModel":"stub-1"}' > "$root/agent/settings.json"
chmod 600 "$root"/agent/*.json
fi
[ -d "$root/demo/.git" ] || { git -C "$root/demo" init -q -b main; git -C "$root/demo" -c user.name=t -c user.email=t@t commit -q --allow-empty -m start; }
export HOME=$root/home LOCAL_STUDIO_DATA_DIR=$root/data EUKHE_CODING_AGENT_DIR=$root/agent EUKHE_DAEMON_SOCKET=$root/d.sock PYTHONDONTWRITEBYTECODE=1
exec "$@"
