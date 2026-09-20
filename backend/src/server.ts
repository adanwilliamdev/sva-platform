import { createServer } from 'node:http';
import { createApp } from './app.js';
import { assertProductionSafe, config } from './config.js';
import { createDb, migrate } from './db.js';
import { seedDatabase } from './seed.js';
import { attachSocket } from './socket.js';

assertProductionSafe();

const handle = createDb();
await migrate(handle);

if (config.runSeed) {
  try {
    await seedDatabase(handle);
  } catch (err) {
    console.error('⚠️ Erro ao executar seed:', err);
  }
}

const app = createApp(handle);
const httpServer = createServer(app);
const io = attachSocket(httpServer, handle.db);

httpServer.listen(config.port, () => {
  console.log(`🚀 SVA API em http://localhost:${config.port} (${handle.dialect})`);
});

async function shutdown(signal: string) {
  console.log(`\n${signal} recebido, encerrando...`);
  await io.close();
  httpServer.close(async () => {
    await handle.db.destroy();
    process.exit(0);
  });
  setTimeout(() => process.exit(1), 10_000).unref();
}

process.on('SIGINT', () => void shutdown('SIGINT'));
process.on('SIGTERM', () => void shutdown('SIGTERM'));
