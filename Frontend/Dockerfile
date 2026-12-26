# Étape 1 : compiler le front (React / Vite)
FROM node:24-slim AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY . .
# service de transcription (bouton « Dicter ») ; vide : pas de bouton
ARG VITE_SPEECH_URL=
RUN npm run build

# Étape 2 : nginx sert les fichiers et relaie /api vers la Gateway
FROM nginx:1.29-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 80
