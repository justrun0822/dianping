FROM node:22-alpine AS builder

WORKDIR /app

COPY hmdp-frontend-vue/package*.json ./
RUN --mount=type=cache,target=/root/.npm npm ci

COPY hmdp-frontend-vue/ ./
RUN npm run build

FROM nginx:1.27-alpine

COPY --from=builder /app/dist /usr/share/nginx/html
COPY hmdp-frontend-html/imgs /usr/share/nginx/html/imgs
COPY nginx.conf /etc/nginx/conf.d/default.conf

RUN chown -R nginx:nginx /usr/share/nginx/html /var/cache/nginx /var/run \
    && sed -i 's/listen 80;/listen 8080;/' /etc/nginx/conf.d/default.conf \
    && sed -i 's#^[[:space:]]*pid[[:space:]].*;#pid /tmp/nginx.pid;#' /etc/nginx/nginx.conf

USER nginx

EXPOSE 8080
