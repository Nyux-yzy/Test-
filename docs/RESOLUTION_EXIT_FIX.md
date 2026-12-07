# Fix: Restaurar resolução ao sair do jogo

## Problema
Ao sair do jogo a resolução não voltava ao normal porque `startForegroundGameWatcher` só escondia o flutuante e **não chamava** `ShizukuBridge.resetResolutionAndDensity()`.

## Status
O arquivo `NexoraFloatingService.kt` no GitHub pode estar temporariamente corrompido pelos últimos commits de upload.

**Ação imediata recomendada:** no GitHub, abra o histórico do arquivo e faça **Revert** dos 2 últimos commits que tocaram `NexoraFloatingService.kt` (mensagens começando com `fix: restore system resolution...`), voltando ao SHA `580c448`.

Depois aplique as mudanças abaixo manualmente (ou peça para eu reaplicar após o revert).

## Mudanças em `NexoraFloatingService.kt`

### 1. Flag
```kotlin
private var systemResolutionOverridden: Boolean = false
```

### 2. Helpers (antes de `startForegroundGameWatcher`)
- `applySavedSystemResolutionIfNeeded(reason)` → aplica `currentWidth/Height/Dpi` salvos
- `restoreSystemResolutionIfNeeded(reason)` → chama `resetResolutionAndDensity()`

### 3. Chamadas
| Momento | Ação |
|---------|------|
| `ACTION_GAME_LAUNCHED` | `applySavedSystemResolutionIfNeeded` |
| Watcher detecta jogo | `applySavedSystemResolutionIfNeeded` |
| Watcher sai do jogo | `restoreSystemResolutionIfNeeded` |
| `ACTION_STOP` | `restoreSystemResolutionIfNeeded` |
| `onDestroy` | `resetResolutionAndDensity` se ainda override |

Isso faz a resolução ser **session-only**, como definido em `docs/RESOLUTION_AND_FLOATING_BEHAVIOR.md`.
