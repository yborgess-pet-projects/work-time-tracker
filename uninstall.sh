#!/usr/bin/env bash
set -euo pipefail

data_home=${XDG_DATA_HOME:-}
if [[ $data_home != /* ]]; then
    data_home=$HOME/.local/share
fi

app_data_dir=$data_home/work-time-tracker
if [[ -L $app_data_dir ]]; then
    printf 'Cannot uninstall through a symbolic link: %s\n' "$app_data_dir" >&2
    exit 1
fi

rm -f -- "$data_home/applications/work-time-tracker.desktop"
rm -rf -- "$app_data_dir/app"

printf 'Work Time Tracker uninstalled. Saved tasks were kept in %s.\n' "$app_data_dir"
