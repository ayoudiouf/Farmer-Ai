# Étape 1 : build Angular (production)
FROM node:20-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npx ng build --configuration production

# Étape 2 : Caddy sert les fichiers statiques et gère le HTTPS
FROM caddy:2-alpine
COPY --from=build /app/dist/farmerai-frontend/browser /srv
