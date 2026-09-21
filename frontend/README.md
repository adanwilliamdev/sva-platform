# SVA — Frontend

Next.js 16 (App Router) + TypeScript + Tailwind v4 + shadcn/ui + TanStack Query. Veja o [README principal](../README.md).

```bash
cp .env.example .env.local
npm install
npm run dev          # http://localhost:3000
npm run lint && npm run typecheck && npm test && npm run build
```

- `src/api/*`: chaves de cache, chamadas e hooks (`useQuery`/`useMutation`) por domínio. Mensagens de sucesso/erro (toasts) ficam nos `meta` de cada hook e são exibidas pelo `QueryClient` (`src/lib/query-client.ts`).
- `src/lib/api-client.ts`: cliente HTTP (`fetch`), token Bearer, tratamento global de 401.
- `src/lib/chat-socket.ts` + `src/providers/chat-socket-provider.tsx`: WebSocket com reconexão; eventos viram invalidações do cache.
- `src/components/ui`: componentes shadcn/ui. O tema (tokens `--background`, `--primary`…) está em `src/app/globals.css`.
- As fontes usam `next/font/google` (baixadas no build): o `npm run build` precisa de acesso à internet.
