## 1. Como instalar o backend

**O que precisa ter na máquina**

- JDK 25
- Git
- Internet na primeira vez (o Gradle baixa as dependências)
- Uma conta no GitHub (para fazer o login)

Não precisa instalar o Gradle, porque o projeto já traz o `gradlew`.

**Passo 1 – Baixar o código**

```
git clone https://github.com/victormunarim/fatura.git
cd fatura
git checkout melhorias1
```

**Passo 2 – Compilar e rodar os testes**

```
.\gradlew.bat build        (Windows)
./gradlew build            (Linux/macOS)
```

**Passo 3 – Registrar a aplicação no GitHub (necessário para o login)**

1. Entrar em <https://github.com/settings/applications/new> (tela "Register a new OAuth app").
2. Preencher:
   - **Application name:** qualquer nome (ex.: Projeto Backend Fatura)
   - **Homepage URL:** `http://localhost:8080`
   - **Redirect URI** (em versões antigas da tela aparece como *Authorization callback URL*): `http://localhost:8080/login/oauth2/code/github`
3. Clicar em **Register application**.
4. Copiar o **Client ID** e clicar em **Generate a new client secret** para gerar o **Client Secret**. O secret só aparece uma vez, então copie na hora.

**Passo 4 – Informar o Client ID e o Client Secret**

Colocamos esses dois valores em variáveis de ambiente, e não dentro do projeto, para o secret não ir parar no GitHub.

PowerShell (Windows):

```
$env:GITHUB_CLIENT_ID="cole_o_client_id"
$env:GITHUB_CLIENT_SECRET="cole_o_client_secret"
```

Linux/macOS:

```
export GITHUB_CLIENT_ID="cole_o_client_id"
export GITHUB_CLIENT_SECRET="cole_o_client_secret"
```

Se rodar pelo IntelliJ, vá em *Run > Edit Configurations > FaturaApplication*, abra **Modify options**, marque **Environment variables** e preencha assim:
`GITHUB_CLIENT_ID=...;GITHUB_CLIENT_SECRET=...`

Sem essas variáveis a aplicação até sobe, mas o botão de login não funciona.

---

## 2. Como implantar (deploy) e executar

**Opção A – Rodar direto pelo Gradle**

```
.\gradlew.bat bootRun
```

**Opção B – Gerar o `.jar` e executar**

```
.\gradlew.bat bootJar
java -jar build/libs/fatura-0.0.1-SNAPSHOT.jar
```

Para colocar em outra máquina ou servidor:

1. Instalar o JDK 25 nela.
2. Copiar o arquivo `.jar` e a pasta `fatura/` (com o `itau_extrato.pdf` dentro).
3. Definir as duas variáveis de ambiente do passo 4.
4. Executar o `java -jar` **de dentro da pasta onde está a pasta `fatura/`**, porque a aplicação procura o PDF em `fatura/itau_extrato.pdf` e monitora essa pasta.
5. Se o endereço não for `localhost:8080`, trocar a **Homepage URL** e a **Redirect URI** no GitHub pelo endereço novo. Para mudar a porta: `java -jar build/libs/fatura-0.0.1-SNAPSHOT.jar --server.port=9090`.

**Detalhe importante:** o banco é o H2 em memória, então os dados (inclusive os usuários cadastrados) somem quando a aplicação é reiniciada.

**Como conferir que está funcionando**

1. No log deve aparecer `Started FaturaApplication`.
2. Abrir `http://localhost:8080`: aparece a página inicial com os links "Entrar com GitHub" e "Sair".
3. Clicar em "Entrar com GitHub", autorizar, e a tela seguinte (`/usuario`) mostra o cadastro do usuário.
4. Abrir `http://localhost:8080/swagger-ui/index.html`, executar `POST /faturas` e depois `GET /compras`.

---

## 3. Como cada extensão foi implementada

### 3.1 Autenticação e autorização (OAuth2 com GitHub)

**O que fizemos.** O usuário entra com a conta do GitHub. Nós não guardamos senha nenhuma: quem confere a identidade é o GitHub. Depois do login, o servidor guarda a sessão (cookie `JSESSIONID`), ou seja, **a sessão fica no servidor**. Seguimos a atividade de aula "uma aplicação que se autentica via GitHub".

**Como funciona o login, passo a passo**

1. O usuário clica em "Entrar com GitHub" (`/oauth2/authorization/github`).
2. O GitHub pede a autorização e devolve o usuário para `/login/oauth2/code/github`.
3. O Spring Security confere o retorno e cria a sessão.
4. Na primeira vez, nosso código cadastra o usuário no banco.
5. O usuário é levado para `/usuario`, que mostra o cadastro dele.
6. Para sair, o link "Sair" (`/logout`) apaga a sessão e o cookie.

**Cadastro do usuário.** A tabela `Usuario` guarda `id`, `login`, `nome` e `email`. A identificação (o `login`) vem do GitHub. O e-mail pode vir vazio se a pessoa não o deixa público no GitHub.

**Autorização (quem pode o quê).** A regra é simples:

| Quem | Acessa |
|---|---|
| Sem login | Página inicial e documentação (Swagger) |
| Logado | Tudo o que é protegido: `/usuario`, `/compras/**`, `/faturas/**`, `/ws` e `/h2-console/**` |

Quem tenta entrar numa rota protegida sem login é mandado para o login do GitHub. **Ainda não existem papéis diferentes** (usuário comum e administrador): todo usuário logado usa toda a API. Preferimos manter simples e seguir só o que foi visto em aula.

**Arquivos principais**

| Arquivo | Para que serve |
|---|---|
| `SecurityConfig.java` | Regras de acesso, login, logout e cadastro no primeiro login |
| `Usuario.java` e `UsuarioRepository.java` | O cadastro do usuário no banco |
| `UsuarioController.java` | `GET /usuario`, mostra quem está logado |
| `index.html` | Links "Entrar com GitHub" e "Sair" |
| `application.properties` | Client ID e Client Secret |
| `build.gradle` | Dependência `spring-boot-starter-security-oauth2-client` |

**Parâmetros e configurações**

| Propriedade | Valor |
|---|---|
| `spring.security.oauth2.client.registration.github.client-id` | Vem da variável `GITHUB_CLIENT_ID` |
| `spring.security.oauth2.client.registration.github.client-secret` | Vem da variável `GITHUB_CLIENT_SECRET` |


**Software adicional:** Spring Security OAuth2 Client e uma aplicação cadastrada no GitHub (OAuth App).

---

### 3.2 Controle de recursos (limite de requisições)

**O que fizemos.** Colocamos um limite de quantas requisições cada cliente pode fazer por minuto. Usamos a biblioteca **bucket4j**, em vez de programar o controle do zero, como o enunciado pedia.

**Como funciona.** Imagine um balde de fichas: cada requisição gasta uma ficha, e o balde se enche aos poucos, de forma contínua. Quando acabam as fichas, a requisição é recusada. Configuramos o reabastecimento contínuo (`refillGreedy`), que na prática funciona como um **balde furado**.

**Onde está.** O arquivo `RateLimitFilter.java` é um filtro que olha toda requisição antes de ela chegar aos controllers. Ele só se aplica à API (`/compras`, `/faturas` e `/ws`).

**Os três limites**

| Perfil | Vale para | Limite padrão | Propriedade |
|---|---|---|---|
| Global | Todas as requisições limitadas, de todos os clientes somados | 100 por minuto | `ratelimit.global-por-minuto` |
| Leitura (por IP) | `GET` em `/compras/**` | 30 por minuto | `ratelimit.leitura-por-minuto` |
| Pesado (por IP) | `POST /faturas`, `DELETE /faturas/deleta` e a conexão em `/ws` | 5 por minuto | `ratelimit.pesado-por-minuto` |

Cada IP tem o seu próprio balde, então um cliente que abusa não atrapalha os outros. Fizemos um perfil "pesado" mais restrito porque processar o PDF e apagar dados custam mais do que uma consulta.

**Quando o limite estoura.** O servidor responde com o código **429** (Too Many Requests), o cabeçalho `Retry-After: 60` (esperar 60 segundos) e a mensagem "Limite de requisições excedido. Tente novamente mais tarde."

**O que não é limitado:** a página inicial, o Swagger, o console do H2, o login e o `/usuario`.

**Como mudar os valores.** Edite as três propriedades `ratelimit.*` no `application.properties`, ou passe na hora de executar, por exemplo: `java -jar build/libs/fatura-0.0.1-SNAPSHOT.jar --ratelimit.pesado-por-minuto=2`.

**Software adicional:** a biblioteca `com.bucket4j:bucket4j_jdk17-core`, versão 8.23.0 (no `build.gradle`).

---

### 3.3 Melhoria de responsividade (não implementada, com justificativa)

**Decisão.** Procuramos no backend algum processamento demorado que ficasse esperando e pudesse ser feito em paralelo (com threads ou programação assíncrona). **Não encontramos um caso em que isso valha a pena**, então não implementamos. Os motivos:

**1. O único trabalho mais pesado é rápido.** É o `POST /faturas`, que lê o PDF, interpreta as linhas e salva no banco.

Esses tempos são só do processamento. Foram medidos na máquina de desenvolvimento, sem contar a parte de rede da requisição.

**2. As etapas dependem uma da outra.** Só dá para interpretar depois de ler, e só dá para salvar depois de interpretar. Não existe uma parte independente para rodar ao mesmo tempo.

**3. Não há espera de rede.** O PDF está no próprio disco e o banco (H2) fica na memória. As consultas (`GET`) são leituras simples nesse banco.

**4. O único serviço externo é o GitHub, e só no login.** Acontece uma vez por sessão e cada passo depende do anterior, então também não dá para paralelizar.

**5. A parte que poderia travar já roda separada.** O monitor da pasta `fatura/` trabalha em uma thread própria.

Usar threads ou programação assíncrona aqui deixaria o código mais complicado sem ganho perceptível. **Isso mudaria** se o sistema passasse a receber PDFs grandes ou muitos de uma vez, ou a usar um banco ou uma API externa mais lentos. Nesse caso, o `POST /faturas` seria o primeiro candidato.