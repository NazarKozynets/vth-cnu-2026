import { createHash } from 'node:crypto';
import { spawnSync } from 'node:child_process';
import { existsSync, statSync } from 'node:fs';
import { mkdir, readFile, writeFile } from 'node:fs/promises';
import os from 'node:os';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import * as prettier from 'prettier';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const checkOnly = process.argv.includes('--check');
const requestedPaths = process.argv.slice(2).filter((argument) => argument !== '--check');
const formatterVersion = '2.0.0';
const formatterHash = 'c78feb48c549fa7114b7ea11db3b456808f7b371ffe84e6643a44dd2f9588639';
const cache = path.join(os.tmpdir(), 'vth-format-tools');
const formatterName = `google-java-format-${formatterVersion}-all-deps.jar`;
const formatterPath = path.join(cache, formatterName);
const formatterUrl =
  'https://repo.maven.apache.org/maven2/com/google/googlejavaformat/google-java-format/' +
  `${formatterVersion}/${formatterName}`;

function run(command, args, options = {}) {
  const result = spawnSync(command, args, {
    cwd: root,
    encoding: 'utf8',
    maxBuffer: 16 * 1024 * 1024,
    ...options,
  });
  if (result.error) throw result.error;
  if (result.status !== 0) {
    throw new Error(result.stderr || `${command} exited with status ${result.status}`);
  }
  return result.stdout;
}

async function ensureJavaFormatter() {
  let bytes = existsSync(formatterPath) ? await readFile(formatterPath) : null;
  if (!bytes || createHash('sha256').update(bytes).digest('hex') !== formatterHash) {
    const response = await fetch(formatterUrl);
    if (!response.ok) throw new Error(`Java formatter download failed: HTTP ${response.status}`);
    bytes = Buffer.from(await response.arrayBuffer());
    if (createHash('sha256').update(bytes).digest('hex') !== formatterHash) {
      throw new Error('Java formatter checksum mismatch');
    }
    await mkdir(cache, { recursive: true });
    await writeFile(formatterPath, bytes);
  }
}

async function main() {
  if (!requestedPaths.length) {
    throw new Error('Specify individual task files after --; repository-wide formatting is disabled');
  }
  const selectors = requestedPaths.map((requested) => {
    if (requested.startsWith('--')) throw new Error(`Unknown option: ${requested}`);
    const relative = path.relative(root, path.resolve(root, requested));
    if (relative === '..' || relative.startsWith(`..${path.sep}`) || path.isAbsolute(relative)) {
      throw new Error('Formatting targets must stay inside the code repository');
    }
    if (!existsSync(path.resolve(root, requested)) || !statSync(path.resolve(root, requested)).isFile()) {
      throw new Error('Specify existing individual files; directory formatting is disabled');
    }
    return relative.split(path.sep).join('/');
  });
  const files = run('git', ['ls-files', '-z', '--cached', '--others', '--exclude-standard'])
    .split('\0')
    .filter(Boolean)
    .filter((file) => existsSync(path.join(root, file)))
    .filter((file) => selectors.includes(file));
  const javaFiles = files.filter((file) => file.endsWith('.java'));
  if (javaFiles.length) await ensureJavaFormatter();

  let checked = 0;
  let changed = 0;
  for (const file of files) {
    const absolute = path.join(root, file);
    const isJava = file.endsWith('.java');
    if (!isJava && !/\.(m?js|css|html|json|ya?ml)$/.test(file)) continue;
    if (
      !isJava &&
      (
        await prettier.getFileInfo(absolute, {
          ignorePath: path.join(root, '.prettierignore'),
        })
      ).ignored
    )
      continue;

    const source = await readFile(absolute, 'utf8');
    let formatted;
    if (isJava) {
      // stdin avoids Windows code-page corruption of paths containing Cyrillic characters.
      formatted = run(
        'java',
        [
          '-jar',
          formatterPath,
          '--aosp',
          '--cleanup=false',
          '--skip-reflowing-long-strings',
          '--assume-filename',
          path.basename(file),
          '-',
        ],
        { cwd: os.tmpdir(), input: source },
      );
    } else {
      const config = await prettier.resolveConfig(absolute, { editorconfig: true });
      formatted = await prettier.format(source, { ...config, filepath: absolute });
    }
    formatted = formatted.replace(/\r\n/g, '\n');
    checked += 1;
    if (source === formatted) continue;
    changed += 1;
    if (!checkOnly) await writeFile(absolute, formatted, 'utf8');
    console.log(`${checkOnly ? 'Needs formatting' : 'Formatted'}: ${file}`);
  }
  if (selectors.length && !checked)
    throw new Error('No supported source files matched the targets');
  console.log(`Checked ${checked} files; ${changed} ${checkOnly ? 'need formatting' : 'updated'}.`);
  if (checkOnly && changed) process.exitCode = 1;
}

main().catch((error) => {
  console.error(error.message);
  process.exitCode = 1;
});
