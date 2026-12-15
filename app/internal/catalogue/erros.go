package catalogue

import "errors"

// Erros de domínio. Quem chama compara com erros.IS; a mensagem
//detalhada vem do fmt.Errorf com %w que embrulha cada um.

var (
	ErrCodigoInvalido       = errors.New("código inválido")
	ErrCodigoDuplicado      = errors.New("código já existe entre os irmãos")
	ErrNoNaoEncontrado      = errors.New("nó não encontrado")
	ErrNivelErrado          = errors.New("nível errado")
	ErrSomenteAbaixoDoFundo = errors.New("operação só vale abaixo do fundo")
	ErrSemDefinicao         = errors.New("o nó não tem definição própria")
	ErrRefFluxoInvalida     = errors.New("refenrência de fluxo inválida")
	ErrFluxoInexistente     = errors.New("fluxo não cadastrado")
	ErrFluxoDuplicado       = errors.New("fluxo já cadastrado")
	ErrFluxoSemEtapadas     = errors.New("fluxp sem etapas")
	ErrEtapaDesconhecida    = errors.New("etapa não existe no registro")
	ErrImplDesconhecida     = errors.New("implementação não existe para a etapa")
	ErrEtapaRepetida        = errors.New("etapa repetida no fluxo")
	ErrLayoutInvalido       = errors.New("layout de carga desconhecido")
	ErrSemConfiguracao      = errors.New("nenhum ancestral define a configuração")
)
