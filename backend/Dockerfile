FROM node:24-alpine
ENV NODE_ENV=production
WORKDIR /app
COPY package.json ./
RUN npm install --omit=dev --ignore-scripts
COPY --chown=node:node src ./src
USER node
EXPOSE 8787
CMD ["node", "src/server.ts"]
