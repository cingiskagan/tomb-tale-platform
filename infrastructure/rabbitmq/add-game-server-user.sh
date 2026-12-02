#!/bin/sh
# Creates the game server's user, or resets its password (ADR 0039). Each game
# server instance declares its own queue, game-server.<instance id>, and binds it
# to item.events with the key inventory.changed alone. It publishes nothing.
set -eu
user="${GAME_SERVER_RABBITMQ_USER:?}"
password="${GAME_SERVER_RABBITMQ_PASSWORD:?}"
rabbitmqctl -q add_user "$user" "$password" 2>/dev/null || rabbitmqctl -q change_password "$user" "$password"
rabbitmqctl -q set_permissions -p / "$user" '^game-server\.' '^game-server\.' '^(game-server\..*|item\.events)$'
rabbitmqctl -q set_topic_permissions -p / "$user" item.events '^$' '^inventory\.changed$'
