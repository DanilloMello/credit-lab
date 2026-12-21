package catalogue

import "errors"

// Domain errors. Callers compare with errors.Is; the detailed message
// comes from the fmt.Errorf with %w that wraps each one.

var (
	ErrInvalidCode       = errors.New("invalid code")
	ErrDuplicateCode     = errors.New("code already exists among siblings")
	ErrNodeNotFound      = errors.New("node not found")
	ErrWrongLevel        = errors.New("wrong level")
	ErrOnlyBelowFund     = errors.New("operation only valid below the fund")
	ErrNoDefinition      = errors.New("node has no definition of its own")
	ErrInvalidFlowRef    = errors.New("invalid flow reference")
	ErrFlowNotFound      = errors.New("flow not registered")
	ErrFlowAlreadyExists = errors.New("flow already registered")
	ErrFlowWithoutSteps  = errors.New("flow without steps")
	ErrUnknownStep       = errors.New("step does not exist in the registry")
	ErrUnknownImpl       = errors.New("implementation does not exist for the step")
	ErrRepeatedStep      = errors.New("step repeated in the flow")
	ErrInvalidLayout     = errors.New("unknown load layout")
	ErrNoConfiguration   = errors.New("no ancestor defines the configuration")
)
