# SENSI X / Y EXTREMA (até 20x)

## Problema
1. Valores eram limitados a **5.0x** em vários arquivos
2. Mover o slider **não aplicava** no sistema — só o botão APLICAR chamava Shizuku
3. `pointer_speed` do Android só vai até 7 (máximo do sistema)

## O que mudar

### PreferencesRepository.kt — setSensiXY
Clamp: `0.5f..20.0f`

### NexoraPrivilegedService.kt
- `applyTouchSensitivity` / `applyDragCurve`: clamp `0.5f..20.0f`
- `applyTouchBoostInternal`: weighted alto → pointer_speed 7 + tap_timeout baixo

### NexoraFloatingService.kt — onChangeSensiXY
Ao mover o slider, chamar **na hora**:
```kotlin
ShizukuBridge.applyDragCurve(sensiX, sensiY, dragEnabled, dragIntensity, touchBoost = true)
```

### FloatingModMenuViewBuilder.kt
- maxScale = 20.0f, minScale = 0.5f

### FloatingModMenuControlCard.kt
- valueRange = 0.5f..20.0f

## Arquivos corrompidos
Reverter no GitHub os commits que quebraram:
- `NexoraFloatingService.kt`
- `NexoraPrivilegedService.kt`

## Teste rápido (Shizuku)
```bash
settings put system pointer_speed 7
settings put system tap_timeout 16
settings put system long_press_timeout 100
```
