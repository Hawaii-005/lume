# Lume — fotómetro universal

App Android nativa (Kotlin, Jetpack Compose, CameraX, minSdk 26) para medir luz e calcular exposição para **qualquer câmara** (DSLR, mirrorless, telemóvel ou película). Sem perfis nem opções de câmara: a app não pergunta nem guarda que câmara tens. Tudo local: sem servidor, sem contas, sem publicidade.

## Funcionalidades

- **Fontes**: sensor de luz ambiente (incidente, predefinido ao abrir), câmara traseira e câmara frontal (refletida). Calibração independente por fonte.
- **Matemática**: EV100 = log₂(N²/t); incidente lux ≈ 2,5 × 2^EV; refletida a partir da pré-visualização com K = 12,5; compensação em terços, ND e CPL/PL (−1,5 EV); combinações equivalentes nos incrementos padrão da fotografia, em terços.
- **Ecrã principal**: combinação abertura · velocidade · ISO em tamanho grande, arco de lux logarítmico (1 a 100K), EV e foot-candles, unidades alternáveis, bloquear leitura.
- **Rodas de scroll** de Abertura / Velocidade / ISO: deslizar o polegar roda com inércia e encaixe em cada terço, tocar num vizinho salta para ele, cadeado por roda.
- **Multiponto** na câmara: toca em vários pontos; EV de cada ponto, média e contraste da cena.
- **Estúdio**: histograma ao vivo, Kelvin estimado (com tradução para balanço de brancos da câmara), zebras de queimadas/escuras com limiares ajustáveis, calculadora ND e longa exposição com temporizador Bulb, rácios principal/preenchimento a partir de duas leituras incidentes.
- **Escalas universais** em terços de ponto: ISO 50–102400, abertura f/0.95–f/64, velocidade 60 s–1/16000. Aviso genérico de velocidade lenta e, em modo flash, lembrete para manter a velocidade igual ou abaixo da sincronização da câmara.
- **Medições salvas** (data, fonte, EV, lux, combinação, Kelvin, pontos, margem) com **exportação CSV**.
- **Precisão**: calibração em dois pontos por fonte (luz fraca e luz forte, interpolados), margem de incerteza visível (±30% sem calibrar, ±10% calibrado), deteção de cintilação (amostragem de ~120 ms), guia de posição incidente, sistema de zonas I–IX sobre os pontos, bracketing sugerido quando o contraste ≥ 4 pontos, modo cinema (fps × ângulo de obturador, regra dos 180° e ND necessário), luminância em cd/m² na refletida, gelatina por mireds no Kelvin.
- **Definições**: unidade, modo flash, ecrã sempre ligado com brilho controlado.
- Modo claro/escuro automático a seguir o sistema.

## Como calibrar (cartão cinzento de 18%)

O sensor do telemóvel desvia tipicamente 0,5 a 1 ponto sem calibração.

1. Põe um cartão cinzento de 18% em luz uniforme.
2. A câmara mede (pontual ou central) e anota EV/abertura/velocidade/ISO.
3. Abre o Lume na mesma luz, na fonte certa, e mede ao lado do cartão.
4. Em **Calibração**, ajusta o desvio dessa fonte (passos de 0,1 EV) até os valores baterem.
5. Repete em luz fraca se usares o telemóvel no escuro. O desvio fica guardado por fonte.

## O que o Lume não faz

- **Não mede o clarão do flash.** Ajuda no retrato com flash com a sincronização, a exposição ambiente e os rácios a partir da luz contínua/modeladora.
- Kelvin e histograma são **estimativas** da pré-visualização, não medições de laboratório.
- Abaixo de cerca de EV 2 a leitura perde confiança e a app avisa.
- A leitura incidente sem cúpula difusora é aproximada.

## Compilar e instalar

```bash
export JAVA_HOME=/Volumes/Arquivos/jdk17/Contents/Home
export ANDROID_HOME=/Volumes/Arquivos/android-sdk
cd ~/lume
./gradlew testDebugUnitTest          # testes de EV, ND, compensação, rácios, lux/fc
./gradlew assembleDebug              # APK de depuração
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

APK: `app/build/outputs/apk/debug/app-debug.apk`.

## Estrutura

- `Exposicao.kt` — matemática pura (testada em `app/src/test/.../ExposicaoTest.kt`), escalas padrão em terços.
- `Estado.kt` — estado da app, combinação/lock das rodas, persistência (SharedPreferences).
- `Camara.kt` — CameraX: pré-visualização, análise de luma/histograma/Kelvin, zebras.
- `Inicio.kt`, `Outros.kt`, `MainActivity.kt`, `Ui.kt`, `Tema.kt` — interface Compose (visual Liquid Glass × One UI 10).
- `lume-icone/` — ícone (íris pastel) em 48–1024 px, incluindo 432 px para ícone adaptativo Android e 512 px para a loja.

## Simplificações deliberadas

- `ponytail:` o EV refletido vem dos parâmetros de exposição da pré-visualização e da luma média (K = 12,5 aplicado via pré-visualização) — se um dia houver acesso ao RAW, substituir por leitura de luminância real.
- `ponytail:` o Kelvin é estimado pelos ganhos médios R/B da pré-visualização; substituir por leitura de `COLOR_CORRECTION_GAINS` se for preciso rigor.
- `ponytail:` o vidro líquido é simulado com superfícies translúcidas e bordas claras sobre um degradê pastel; usar blur nativo (RenderEffect) em Android 12+ se se quiser o efeito real de refração.
- `ponytail:` a deteção de cintilação usa as leituras do sensor de luz a ~200 Hz, sem análise de frequência; trocar por FFT se for preciso distinguir 100/120 Hz.
