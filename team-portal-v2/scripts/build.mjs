import { mkdirSync, readFileSync, writeFileSync } from 'node:fs';
const project = JSON.parse(readFileSync('worker/firebase-project.json', 'utf8'));
const source = readFileSync('worker/index.js', 'utf8')
  .replace('__FIREBASE_PROJECT_ID__', project.projectId)
  .replace('__HTML__', () => JSON.stringify(readFileSync('worker/page.html', 'utf8')));
mkdirSync('dist/server', { recursive: true });
writeFileSync('dist/server/index.js', source);
console.log('Built SplashControll V2 Team Portal');
