#!/bin/sh
# Creates every user but the administrator, or resets its password.
# A service declares nothing: definitions.json declares its queues, their
# bindings and dead-letter policies. It reads only its own queues, and publishes
# only to its own exchange.
# Each game server instance declares its own queue, game-server.<instance id>,
# and binds it to item.events with the keys inventory.changed and drop.granted
# alone. It publishes only character.progress-reported and drop.collected, to
# game.events (ADR 0039, 0044, 0047).
set -eu

# add_user <user> <password> <configure> <write> <read>
add_user() {
  rabbitmqctl -q add_user "$1" "$2" 2>/dev/null || rabbitmqctl -q change_password "$1" "$2"
  rabbitmqctl -q set_permissions -p / "$1" "$3" "$4" "$5"
}

# (?!events) leaves out player.events and its unrouted queue, which ^player\.
# would match too.
add_user "${RABBITMQ_PLAYER_USER:?}" "${RABBITMQ_PLAYER_PASSWORD:?}" '^$' '^player\.events$' '^player\.(?!events)'
add_user "${RABBITMQ_COMMERCE_USER:?}" "${RABBITMQ_COMMERCE_PASSWORD:?}" '^$' '^purchase\.events$' '^commerce\.'
add_user "${RABBITMQ_INVENTORY_USER:?}" "${RABBITMQ_INVENTORY_PASSWORD:?}" '^$' '^item\.events$' '^inventory\.'
add_user "${RABBITMQ_AUDIT_USER:?}" "${RABBITMQ_AUDIT_PASSWORD:?}" '^$' '^$' '^audit\.'
add_user "${GAME_SERVER_RABBITMQ_USER:?}" "${GAME_SERVER_RABBITMQ_PASSWORD:?}" \
  '^game-server\.' \
  '^(game-server\..*|game\.events)$' \
  '^(game-server\..*|item\.events)$'
rabbitmqctl -q set_topic_permissions -p / "$GAME_SERVER_RABBITMQ_USER" item.events '^$' '^(inventory\.changed|drop\.granted)$'
rabbitmqctl -q set_topic_permissions -p / "$GAME_SERVER_RABBITMQ_USER" game.events '^(character\.progress-reported|drop\.collected)$' '^$'
