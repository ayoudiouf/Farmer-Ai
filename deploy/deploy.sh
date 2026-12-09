#!/usr/bin/env bash
# Met à jour le site sur le VPS avec la dernière version de la branche main.
# Lancé automatiquement par GitHub Actions à chaque push, ou à la main :
#   bash /opt/farmerai/deploy/deploy.sh
set -euo pipefail

# Tout est dans main() : bash lit le script en entier avant que git ne le remplace.
main() {
  APP_DIR="${APP_DIR:-/opt/farmerai}"
  BRANCH="${BRANCH:-main}"
  cd "$APP_DIR"

  if [ ! -f .env ]; then
    echo "ERREUR : $APP_DIR/.env introuvable (copier deploy/.env.example et le remplir)." >&2
    exit 1
  fi

  echo "==> Récupération du code ($BRANCH)"
  git fetch --prune origin "$BRANCH"
  git reset --hard "origin/$BRANCH"
  echo "    Version : $(git log -1 --format='%h %s')"

  echo "==> Construction et redémarrage des conteneurs"
  docker compose -f docker-compose.prod.yml up -d --build --remove-orphans

  echo "==> Nettoyage des anciennes images"
  docker image prune -f >/dev/null

  echo "==> Vérification du backend"
  for i in $(seq 1 30); do
    status=$(docker compose -f docker-compose.prod.yml ps --format '{{.State}}' backend 2>/dev/null || true)
    if [ "$status" = "running" ] && docker compose -f docker-compose.prod.yml logs --tail=200 backend 2>/dev/null | grep -q "Started .* in"; then
      echo "    Backend démarré."
      docker compose -f docker-compose.prod.yml ps
      exit 0
    fi
    sleep 5
  done

  echo "ERREUR : le backend n'a pas démarré en 150 s. Derniers logs :" >&2
  docker compose -f docker-compose.prod.yml logs --tail=80 backend >&2
  exit 1
}

main "$@"
