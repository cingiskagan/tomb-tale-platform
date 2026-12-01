#!/bin/sh
# Creates the game server's user, or resets its password. It may only read its
# own queue: no configure, no write (ADR 0039).
set -eu
user="${GAME_SERVER_RABBITMQ_USER:?}"
password="${GAME_SERVER_RABBITMQ_PASSWORD:?}"
rabbitmqctl -q add_user "$user" "$password" 2>/dev/null || rabbitmqctl -q change_password "$user" "$password"
rabbitmqctl -q set_permissions -p / "$user" '^$' '^$' '^game-server\.inventory-changed$'
