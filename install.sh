#!/usr/bin/env bash
set -euo pipefail

project_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
data_home=${XDG_DATA_HOME:-}
if [[ $data_home != /* ]]; then
    data_home=$HOME/.local/share
fi

app_dir=$data_home/work-time-tracker/app
applications_dir=$data_home/applications
desktop_name=work-time-tracker.desktop

if [[ -n ${JAVA_HOME:-} ]]; then
    java=$JAVA_HOME/bin/java
else
    java=$(type -P java) || {
        printf '%s\n' 'Java 21 or newer is required.' >&2
        exit 1
    }
fi
if [[ $java != /* ]]; then
    java=$PWD/$java
fi
if [[ ! -x $java ]]; then
    printf 'Java executable not found: %s\n' "$java" >&2
    exit 1
fi

quote_exec_argument() {
    local argument=$1
    argument=${argument//\\/\\\\}
    argument=${argument//\"/\\\"}
    argument=${argument//\$/\\\$}
    argument=${argument//\`/\\\`}
    argument=${argument//\\/\\\\}
    argument=${argument//%/%%}
    argument=${argument//$'\t'/\\t}
    argument=${argument//$'\n'/\\n}
    argument=${argument//$'\r'/\\r}
    printf '"%s"' "$argument"
}

mvn -B -f "$project_dir/pom.xml" clean package

mkdir -p -- "$app_dir/lib" "$applications_dir"
app_stage=$(mktemp -d -- "$app_dir/.install.XXXXXX")
desktop_stage=
trap 'rm -rf -- "$app_stage"; if [[ -n $desktop_stage ]]; then rm -f -- "$desktop_stage"; fi' EXIT
desktop_stage=$(mktemp -- "$applications_dir/.work-time-tracker.XXXXXX")

install -m 0644 -- "$project_dir/target/work-time-tracker.jar" "$app_stage/"
mkdir -- "$app_stage/lib"
install -m 0644 -- "$project_dir"/target/lib/*.jar "$app_stage/lib/"

while IFS= read -r line; do
    if [[ $line == 'Exec=@EXEC@' ]]; then
        printf 'Exec=%s -jar %s\n' "$(quote_exec_argument "$java")" \
            "$(quote_exec_argument "$app_dir/work-time-tracker.jar")"
    else
        printf '%s\n' "$line"
    fi
done < "$project_dir/packaging/$desktop_name" > "$desktop_stage"
chmod 0644 -- "$desktop_stage"

mv -f -- "$app_stage"/lib/*.jar "$app_dir/lib/"
mv -f -- "$app_stage/work-time-tracker.jar" "$app_dir/"
mv -f -- "$desktop_stage" "$applications_dir/$desktop_name"

printf 'Installed Work Time Tracker. Launch it from the GNOME application menu.\n'
