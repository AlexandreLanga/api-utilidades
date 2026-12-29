# API Utilidades

API REST em Java 21 e Spring Boot para consulta de endereços via ViaCEP, clima via OpenWeatherMap e dados de League of Legends via Riot Games.

## Requisitos

- JDK 21
- Maven 3.9+
- Chaves `OPENWEATHER_API_KEY` e `JWT_SECRET` configuradas
- Para consultar a Riot Games, configure também `RIOT_API_KEY` no ambiente da aplicação.

A aplicação falha no startup com uma mensagem explícita quando `OPENWEATHER_API_KEY` ou `JWT_SECRET` não está configurada. Gere um valor aleatório forte para `JWT_SECRET`. Não coloque chaves reais em arquivos versionados. Em produção, injete os segredos pelo gerenciador de segredos da plataforma.

## Executar

A aplicação também carrega opcionalmente o arquivo `.env` do diretório de execução, no formato Java properties (`NOME=valor`, sem `export` ou aspas envolvendo o valor). Variáveis de ambiente do processo têm precedência. O arquivo não é incluído na imagem Docker nem deve ser versionado; em produção, prefira variáveis de ambiente ou um gerenciador de segredos.

PowerShell:

```powershell
$env:OPENWEATHER_API_KEY = "sua-chave"
$env:JWT_SECRET = "seu-segredo-forte"
mvn spring-boot:run
```

Linux/macOS:

```sh
export OPENWEATHER_API_KEY="sua-chave"
export JWT_SECRET="seu-segredo-forte"
mvn spring-boot:run
```

A página inicial da API fica em <http://localhost:8080/>. Swagger UI: <http://localhost:8080/swagger-ui.html>

## Endpoints

| Método | Endpoint | Observação |
| --- | --- | --- |
| GET | `/api/v1/enderecos/{cep}` | Aceita `01001000` ou `01001-000` |
| GET | `/api/v1/enderecos/busca?uf=RS&cidade=Porto Alegre&logradouro=Domingos` | Pesquisa endereços; cidade e logradouro devem ter ao menos 3 caracteres |
| GET | `/api/v1/clima/cidade?cidade=Chapecó` | Unidade `metric`, `imperial` ou `standard`; idioma padrão `pt_br` |
| GET | `/api/v1/clima/coordenadas?lat=-27.1&lon=-52.6` | Latitude entre -90 e 90; longitude entre -180 e 180 |
| GET | `/api/v1/riot/conta?gameName=Nome&tagLine=BR1&servidor=BR1` | Nível, elos por fila e maestrias de League of Legends; servidor padrão `BR1` |
| GET | `/api/v1/riot/partidas?gameName=Nome&tagLine=BR1` | Até 10 partidas recentes e estatísticas por campeão |
| GET | `/api/v1/riot/desafios?gameName=Nome&tagLine=BR1` | Progresso de desafios e título selecionado |
| GET | `/api/v1/riot/partida-atual?gameName=Nome&tagLine=BR1` | Partida atual, quando disponível para espectador |
| GET | `/actuator/health` | Health check sem detalhes internos |

Erros seguem RFC 7807 (`application/problem+json`). CEP inexistente retorna 404, parâmetros inválidos 400 e indisponibilidade de provedor 503. A busca por endereço segue o [formato oficial do ViaCEP](https://viacep.com.br/), que requer UF, cidade e logradouro; cidade e logradouro precisam ter no mínimo 3 caracteres. A busca pode retornar até 50 correspondências.

Nas consultas Riot, informe separadamente o nome e a tag do Riot ID, sem `#`, e opcionalmente o servidor (por exemplo, `BR1`, `NA1` ou `EUW1`; padrão `BR1`):

- `conta` retorna Riot ID, PUUID, nível, ícone, elos e maestrias com nome e imagem dos campeões. Uma conta sem ranque ou maestrias retorna listas vazias.
- `partidas` retorna até 10 partidas recentes disponíveis em todos os modos, com resultado, campeão, abates, mortes e assistências. As médias e taxas de vitória por campeão são calculadas **somente sobre as partidas retornadas**, não sobre toda a carreira. Tempos de início são em milissegundos desde a época Unix; durações são em segundos.
- `desafios` retorna pontuação, progresso, nomes e descrições disponíveis em português e preferências, incluindo o identificador do título selecionado. Nome ou descrição podem ser nulos se a Riot não fornecer a tradução.
- `partida-atual` retorna `disponivel: false` quando a Riot responde 404. Isso não garante que o jogador esteja fora de partida: determinados jogos podem não estar disponíveis para consulta.

Conta ou invocador inexistente retorna 404; chave Riot ausente ou expirada, falha de provedor ou limite da Riot retornam 503, sem resposta parcial. Imagens e nomes vêm do [Data Dragon](https://developer.riotgames.com/docs/lol#data-dragon), cujo catálogo fica em cache por 24 horas.

Cada consulta de perfil usa quatro requisições à Riot; partidas usam duas mais uma por partida; desafios usam três; partida atual usa duas. O Data Dragon pode exigir duas requisições adicionais ao preencher o cache. Os limites da Riot se aplicam além do limite desta API. Chaves de desenvolvimento expiram a cada 24 horas, e uso público requer uma chave apropriada. Consulte a [documentação e políticas da Riot](https://developer.riotgames.com/docs/portal).

API Utilidades não é endossada pela Riot Games e não reflete as opiniões da Riot Games ou de qualquer pessoa oficialmente envolvida na produção ou gestão de suas propriedades. Riot Games e todas as propriedades associadas são marcas comerciais ou registradas da Riot Games, Inc.

Todas as rotas `/api/**` exigem que o valor configurado em `JWT_SECRET` seja enviado no header `X-API-KEY`. Chave ausente ou inválida retorna 401. A página inicial, documentação OpenAPI e health check não exigem esse header.

## Segurança e operação

- Chaves externas e de acesso à API são configuradas por variáveis de ambiente e não são incluídas na saída nem nos logs da aplicação.
- A API limita cada IP a 60 requisições por minuto por instância, usando token bucket; o limite e a janela podem ser ajustados com `API_RATE_LIMIT_REQUESTS` e `API_RATE_LIMIT_WINDOW`. Requisições excedentes recebem 429 e `Retry-After`. A página de demonstração solicita a chave no navegador e a envia somente no header; não a armazena.
- O rate limit é local à instância e usa o endereço remoto da conexão. Em implantação com múltiplas réplicas ou proxy compartilhado, configure um limite distribuído no gateway/ingress e encaminhamento confiável do IP do cliente.
- Conexões externas têm timeout de conexão de 3 s e leitura de 5 s, sem seguir redirecionamentos. O servidor limita o tempo de estabelecimento da conexão a 5 s e o tamanho dos headers HTTP a 8 KB.
- Circuit breakers para ViaCEP e OpenWeather; cache em memória de CEPs e do catálogo Data Dragon por 24 h.
- O Actuator expõe somente `health` e `info`; detalhes de health e stack traces não são enviados aos clientes.
- A documentação OpenAPI fica habilitada por padrão para desenvolvimento e pode ser desativada na implantação com `OPENAPI_ENABLED=false`.
- A imagem Docker executa como usuário sem privilégios. Para produção, configure TLS no proxy/ingress, limites de tráfego e armazenamento de segredos da plataforma.

## Testes e imagem

```sh
mvn test
docker build -t api-utilidades .
docker run --rm -p 8080:8080 -e OPENWEATHER_API_KEY="$OPENWEATHER_API_KEY" -e JWT_SECRET="$JWT_SECRET" api-utilidades
```

Para executar também o teste de integração real da Riot no servidor BR1, configure `RIOT_LIVE_TEST=true`, `RIOT_TEST_GAME_NAME` e `RIOT_TEST_TAG_LINE` no ambiente de execução, além das chaves necessárias. Esse teste faz chamadas reais e consome o limite da Riot; fica desativado por padrão.

## SonarQube no GitHub Actions

Os workflows separam as validações: `.github/workflows/quality.yml` executa build, testes e verificação JaCoCo (mínimo de 90% de cobertura de linhas) somente em pull requests; `.github/workflows/sonarqube.yml` roda análise após push/merge na `main`, gera a cobertura sem reaplicar o limite local e aguarda o Quality Gate remoto. A chave configurada no `pom.xml` é `AlexandreLanga_api-utilidades`.

Configure no Environment `main` do GitHub:

- Secret `SONAR_TOKEN` com um token de análise do projeto.
- Variable `SONAR_HOST_URL` com `https://sonarcloud.io`.
- Variable `SONAR_ORGANIZATION` com a chave da organização no SonarCloud.

No SonarCloud, atribua ao projeto um Quality Gate com a condição `Coverage is less than 90%` como falha. No GitHub, exija o check `Build and SonarQube / quality-gate` nas regras da branch principal para bloquear merges abaixo da cobertura JaCoCo. Como o plano atual analisa apenas a `main`, o Quality Gate remoto é verificado depois do merge e não pode bloqueá-lo retroativamente; o check pré-merge é o gate local de cobertura.
