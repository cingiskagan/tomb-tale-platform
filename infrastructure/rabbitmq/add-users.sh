#!/bin/sh
# Creates every user but the administrator, or resets its password.
# A service declares and reads only its own queues and dead-letter exchange,
# binds its queues only to the exchanges it reads, and publishes only to its
# own exchange, which definitions.json declares.
# Each game server instance declares its own queue, game-server.<instance id>,
# and binds it to item.events with the key inventory.changed alone. It
# publishes only character.progress-reported, to game.events (ADR 0039, 0044).
set -eu

# add_user <user> <password> <configure> <write> <read>
add_user() {
  rabbitmqctl -q add_user "$1" "$2" 2>/dev/null || rabbitmqctl -q change_password "$1" "$2"
  rabbitmqctl -q set_permissions -p / "$1" "$3" "$4" "$5"
}

# (?!events) leaves out player.events and its unrouted queue, which ^player\.
# would match too.
add_user "${RABBITMQ_PLAYER_USER:?}" "${RABBITMQ_PLAYER_PASSWORD:?}" \
  '^player\.(?!events)' \
  '^player\.(events$|(?!events))' \
  '^(game\.events$|player\.(?!events))'
add_user "${RABBITMQ_COMMERCE_USER:?}" "${RABBITMQ_COMMERCE_PASSWORD:?}" \
  '^commerce\.' \
  '^(purchase\.events|commerce\..*)$' \
  '^((player|item)\.events|commerce\..*)$'
add_user "${RABBITMQ_INVENTORY_USER:?}" "${RABBITMQ_INVENTORY_PASSWORD:?}" \
  '^inventory\.' \
  '^(item\.events|inventory\..*)$' \
  '^((player|purchase)\.events|inventory\..*)$'
add_user "${RABBITMQ_AUDIT_USER:?}" "${RABBITMQ_AUDIT_PASSWORD:?}" \
  '^audit\.' \
  '^audit\..*$' \
  '^((player|purchase|item)\.events|audit\..*)$'
add_user "${GAME_SERVER_RABBITMQ_USER:?}" "${GAME_SERVER_RABBITMQ_PASSWORD:?}" \
  '^game-server\.' \
  '^(game-server\..*|game\.events)$' \
  '^(game-server\..*|item\.events)$'
rabbitmqctl -q set_topic_permissions -p / "$GAME_SERVER_RABBITMQ_USER" item.events '^$' '^inventory\.changed$'
rabbitmqctl -q set_topic_permissions -p / "$GAME_SERVER_RABBITMQ_USER" game.events '^character\.progress-reported$' '^$'
