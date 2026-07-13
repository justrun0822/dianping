#!/bin/sh
set -eu

# Named volumes from older releases may still be owned by root.
mkdir -p /data/uploads
chown -R hmdp:hmdp /data/uploads

exec gosu hmdp "$@"
