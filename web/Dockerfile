FROM node:24-alpine AS construccion
WORKDIR /web
COPY package.json package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci --no-audit --no-fund
COPY . .
RUN npm run build

# nginx sirve la web y reparte la API entre las instancias.
FROM nginx:1.29-alpine
COPY --from=construccion /web/dist /usr/share/nginx/html
