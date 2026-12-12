FROM node:20-slim

# FFmpeg obrigatório para remuxagem limpa de MP3 único sem ID3 no meio
RUN apt-get update && apt-get install -y ffmpeg && rm -rf /var/lib/apt/lists/*

WORKDIR /app
COPY package*.json ./
RUN npm install
COPY . .
RUN npm run build

EXPOSE 3001
CMD ["npm", "start"]
