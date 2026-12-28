# PvP Combat AI (Minecraft 1.8.9 Forge)

Assistente tático client-side. Só recomenda: não mexe na mira, no movimento, nos cliques nem envia pacotes próprios.

**Atenção:** muitos servidores (Hypixel, por exemplo) proíbem mods que dão previsão de mira ou informação tática,
mesmo sem automação. Leia as regras antes de usar; há risco de banimento.

## Compilar pelo GitHub
1. Crie um repositório e envie o conteúdo desta pasta (inclusive `.github`).
2. Aba **Actions** → **Build** → aguarde (ou "Run workflow").
3. Baixe o artefato **PvPCombatAI-jar**, extraia e coloque o `.jar` em `.minecraft/mods` (Forge 1.8.9).

Se falhar, baixe o artefato **logs**.

## Teclas (configuráveis em Controls)
P painel · O liga/desliga a IA · I mostra/oculta o HUD · K editor do HUD · L alterna o alvo

## Como funciona
- **Física:** velocidade e aceleração suavizadas; flecha, arremessáveis e vara simulados tick a tick.
- **Aprendizado:** cadeia de Markov por jogador sobre 9 estados de movimento, salva em `config/pvpcombatai/padroes.dat`
  (até 200 jogadores). O hábito só substitui a física quando errou menos nas previsões anteriores.
- **Confiança:** quantidade de amostras e erro real medido. Sem dados: "dados insuficientes".

## Limites
- Só analisa jogadores com linha de visão (sem informação através de paredes) e ignora invisíveis.
- Dano de queda ignora Feather Falling, Jump Boost e resistência.
- Ping, marcador de mira e trajetória da vara são aproximações.
- O Minecraft não é thread-safe: a análise roda no tick do cliente (com trabalho escalonado);
  apenas a gravação em disco é assíncrona.
- O desempenho não foi medido em jogo.
