// Ejecuta el wrapper de Gradle del backend en Windows, Linux y macOS.
import { spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';

const cwd = fileURLToPath(new URL('../../backend', import.meta.url));
const args = process.argv.slice(2);

const [command, commandArgs] =
  process.platform === 'win32'
    ? ['cmd.exe', ['/c', '.\\gradlew.bat', ...args]]
    : ['sh', ['./gradlew', ...args]];

const result = spawnSync(command, commandArgs, { cwd, stdio: 'inherit' });

if (result.error) {
  console.error(result.error.message);
}
process.exit(result.status ?? 1);
