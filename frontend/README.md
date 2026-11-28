# Learning OS Frontend

Vue 3 + TypeScript + Vite + Vue Router + Pinia + Tailwind CSS + TanStack Vue Query + Axios minimal foundation.

## Prerequisites

- Node.js 22+
- npm 10+

## Install

```bash
cd frontend
npm install
```

## Development

Start the Vite dev server (proxies `/api/*` to `http://localhost:8080` by default, override via `VITE_API_PROXY_TARGET`):

```bash
cd frontend
npm run dev
```

Open `http://localhost:5173` to view the health check page (`GET /api/v1/health`).

## Type Check & Build

```bash
cd frontend
npm run type-check
npm run build
```
