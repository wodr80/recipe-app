# 프론트 (React + Vite) 빌드 후 nginx 서빙
# 로컬 실행 패키지(LOCAL_RUN.md) 전용. 이 개발 VM에서는 Docker 실행 검증이 불가해
# 정적 대조만 마친 상태다.
FROM node:24-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npm run build

FROM nginx:alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 5173
