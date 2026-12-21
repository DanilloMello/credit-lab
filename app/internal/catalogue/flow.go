package catalogue

import (
	"fmt"
	"strconv"
	"strings"
)

// FlowRef points to a flow by name and version, e.g. default/v1.
type FlowRef struct {
	Name    string
	Version int
}

func (r FlowRef) String() string {
	return fmt.Sprintf("%s/v%d", r.Name, r.Version)
}

// ParseFlowRef reads "default/v1".
func ParseFlowRef(s string) (FlowRef, error) {
	name, v, ok := strings.Cut(s, "/v")
	n, err := strconv.Atoi(v)
	if !ok || name == "" || err != nil || n < 1 {
		return FlowRef{}, fmt.Errorf("%w: %q", ErrInvalidFlowRef, s)
	}
	return FlowRef{Name: name, Version: n}, nil
}

// Step is one stage of a flow with the implementation it uses.
type Step struct {
	Name string
	Impl string
}

// Flow is an ordered, linear list of steps. Immutable once registered.
type Flow struct {
	Ref   FlowRef
	Steps []Step
}

// Registry says which steps exist and which implementations each one has.
// It mirrors what the engine can run, and is only used to validate names.
type Registry map[string][]string

// Library holds the registered flows.
type Library struct {
	registry Registry
	flows    map[FlowRef]Flow
}

func NewLibrary(registry Registry) *Library {
	return &Library{registry: registry, flows: map[FlowRef]Flow{}}
}

func (l *Library) Register(f Flow) error {
	if f.Ref.Name == "" || f.Ref.Version < 1 {
		return fmt.Errorf("%w: %s", ErrInvalidFlowRef, f.Ref)
	}
	if _, exists := l.flows[f.Ref]; exists {
		return fmt.Errorf("%w: %s", ErrFlowAlreadyExists, f.Ref)
	}
	if len(f.Steps) == 0 {
		return fmt.Errorf("%w: %s", ErrFlowWithoutSteps, f.Ref)
	}
	seen := map[string]bool{}
	for _, s := range f.Steps {
		impls, ok := l.registry[s.Name]
		if !ok {
			return fmt.Errorf("%w: %q", ErrUnknownStep, s.Name)
		}
		if !contains(impls, s.Impl) {
			return fmt.Errorf("%w: %s(%s)", ErrUnknownImpl, s.Name, s.Impl)
		}
		if seen[s.Name] {
			return fmt.Errorf("%w: %q", ErrRepeatedStep, s.Name)
		}
		seen[s.Name] = true
	}
	// Keep our own copy, so the caller cannot change the flow afterwards.
	f.Steps = append([]Step(nil), f.Steps...)
	l.flows[f.Ref] = f
	return nil
}

func (l *Library) Lookup(ref FlowRef) (Flow, error) {
	f, ok := l.flows[ref]
	if !ok {
		return Flow{}, fmt.Errorf("%w: %s", ErrFlowNotFound, ref)
	}
	return f, nil
}

func contains(list []string, s string) bool {
	for _, x := range list {
		if x == s {
			return true
		}
	}
	return false
}
