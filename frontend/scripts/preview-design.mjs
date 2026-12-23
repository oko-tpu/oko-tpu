// Локальный просмотр экранов на демоданных. Не используется в сборке и деплое.
import { spawn } from 'node:child_process';

const env = { ...process.env, OKO_PREVIEW_NO_AUTH: '1', VITE_OKO_DESIGN_PREVIEW: '1' };
const children = [
  spawn('node', ['mock/server.mjs'], { stdio: 'inherit', env }),
  spawn('node', ['node_modules/vite/bin/vite.js', '--host', '127.0.0.1'], { stdio: 'inherit', env }),
];

const stop = () => {
  for (const child of children) child.kill();
};
process.on('SIGINT', stop);
process.on('SIGTERM', stop);
