import { spawnSync } from 'node:child_process'
import { existsSync, readFileSync, writeFileSync, appendFileSync, mkdirSync } from 'node:fs'
import { homedir, platform, arch } from 'node:os'
import { join, delimiter, basename, dirname } from 'node:path'

export const windows = platform() === 'win32'
export const system = platform() + '-' + arch()
export const home = join(homedir(), '.wp-acre')
export const bin = join(home, 'bin')

export function worldPainter() {
    return [
        process.env.WORLDPAINTER_HOME,
        join(process.env.ProgramFiles || 'C:\\Program Files', 'WorldPainter'),
        join(homedir(), 'WorldPainter'),
        '/Applications/WorldPainter.app',
        '/opt/worldpainter', '/usr/share/worldpainter'
    ].find(path => path && existsSync(path))
}

export function java() {
    const wp = worldPainter()
    const roots = [process.env.JAVA_HOME, wp && join(wp, 'jre'), wp && join(wp, 'runtime')]
    const executable = windows ? 'java.exe' : 'java'
    const candidates = [...roots.filter(Boolean).map(dir => join(dir, 'bin', executable)), executable]
    for (const command of candidates) {
        const check = spawnSync(command, ['--list-modules'], { encoding: 'utf8', windowsHide: true })
        if (check.status !== 0) continue
        const modules = new Map(check.stdout.trim().split(/\r?\n/).map(line => line.split('@')))
        if (parseInt(modules.get('java.base'), 10) >= 17 &&
            ['jdk.jshell', 'jdk.compiler', 'jdk.httpserver'].every(name => modules.has(name))) return command
    }
    throw new Error('Use a full JDK 17+ for WorldPainter and set JAVA_HOME or PATH.')
}

export function run(command, args, options = {}) {
    const result = spawnSync(command, args, { stdio: 'inherit', windowsHide: true, ...options })
    if (result.error) throw result.error
    if (result.status !== 0) throw new Error(command + ' failed (' + result.status + ')')
}

export function configurePath(add) {
    if (windows) {
        const action = add
            ? "if ($entries -notcontains $bin) { $entries += $bin }"
            : "$entries = @($entries | Where-Object { $_ -ne $bin })"
        run('powershell.exe', ['-NoProfile', '-NonInteractive', '-Command',
            "$ErrorActionPreference='Stop'; $bin=$env:WP_ACRE_BIN; " +
            "$entries=@([Environment]::GetEnvironmentVariable('Path','User') -split ';' | Where-Object { $_ }); " +
            action + "; [Environment]::SetEnvironmentVariable('Path',($entries -join ';'),'User')"],
            { env: { ...process.env, WP_ACRE_BIN: bin } })
        return
    }
    const shell = basename(process.env.SHELL || 'sh')
    const file = join(homedir(), ({ zsh: '.zshrc', bash: '.bashrc', fish: '.config/fish/config.fish' })[shell] || '.profile')
    const line = shell === 'fish' ? 'set -gx PATH "$HOME/.wp-acre/bin" $PATH' : 'export PATH="$HOME/.wp-acre/bin:$PATH"'
    const text = existsSync(file) ? readFileSync(file, 'utf8') : ''
    if (add && !text.split('\n').includes(line)) {
        mkdirSync(dirname(file), { recursive: true })
        appendFileSync(file, '\n' + line + '\n')
    }
    if (!add && text.includes(line)) writeFileSync(file, text.split('\n').filter(item => item !== line).join('\n'))
}

export function onPath() {
    return (process.env.PATH || '').split(delimiter).includes(bin)
}
