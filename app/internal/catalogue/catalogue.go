package catalogue

import "fmt"

// Load is the file layout and treatment of the load file.
type Load struct {
	Layout string
	Gzip   bool
}

var validLayouts = []string{"positional/v1", "positional/v2"}

// definition is what a node defines for itself. A nil field means "inherits".
type definition struct {
	flow *FlowRef
	load *Load
}

// Catalogue is the hierarchy fund > program > product > modality.
type Catalogue struct {
	library *Library
	nodes   map[ID]definition
}

func New(library *Library) *Catalogue {
	return &Catalogue{library: library, nodes: map[ID]definition{}}
}

func (c *Catalogue) AddFund(code string) (ID, error) {
	if err := validateCode(code); err != nil {
		return "", err
	}
	return c.add(ID(code))
}

func (c *Catalogue) AddChild(parent ID, code string) (ID, error) {
	if _, ok := c.nodes[parent]; !ok {
		return "", fmt.Errorf("%w: %s", ErrNodeNotFound, parent)
	}
	if parent.Level() == Modality {
		return "", fmt.Errorf("%w: a modality has no children", ErrWrongLevel)
	}
	if err := validateCode(code); err != nil {
		return "", err
	}
	return c.add(parent.Child(code))
}

func (c *Catalogue) add(id ID) (ID, error) {
	if _, exists := c.nodes[id]; exists {
		return "", fmt.Errorf("%w: %s", ErrDuplicateCode, id)
	}
	c.nodes[id] = definition{}
	return id, nil
}

func (c *Catalogue) SetFlow(id ID, ref FlowRef) error {
	d, ok := c.nodes[id]
	if !ok {
		return fmt.Errorf("%w: %s", ErrNodeNotFound, id)
	}
	if _, err := c.library.Lookup(ref); err != nil {
		return err
	}
	d.flow = &ref
	c.nodes[id] = d
	return nil
}

func (c *Catalogue) SetLoad(id ID, load Load) error {
	d, ok := c.nodes[id]
	if !ok {
		return fmt.Errorf("%w: %s", ErrNodeNotFound, id)
	}
	if !contains(validLayouts, load.Layout) {
		return fmt.Errorf("%w: %q", ErrInvalidLayout, load.Layout)
	}
	d.load = &load
	c.nodes[id] = d
	return nil
}

// RemoveFlow drops the node's own flow: it goes back to inheriting.
// The fund cannot do that, because it is where the default comes from.
func (c *Catalogue) RemoveFlow(id ID) error {
	d, err := c.removable(id, func(d definition) bool { return d.flow != nil })
	if err != nil {
		return err
	}
	d.flow = nil
	c.nodes[id] = d
	return nil
}

func (c *Catalogue) RemoveLoad(id ID) error {
	d, err := c.removable(id, func(d definition) bool { return d.load != nil })
	if err != nil {
		return err
	}
	d.load = nil
	c.nodes[id] = d
	return nil
}

func (c *Catalogue) removable(id ID, has func(definition) bool) (definition, error) {
	d, ok := c.nodes[id]
	if !ok {
		return definition{}, fmt.Errorf("%w: %s", ErrNodeNotFound, id)
	}
	if id.Level() == Fund {
		return definition{}, fmt.Errorf("%w: %s", ErrOnlyBelowFund, id)
	}
	if !has(d) {
		return definition{}, fmt.Errorf("%w: %s", ErrNoDefinition, id)
	}
	return d, nil
}

// Origin is a value and the node it came from.
type Origin[T any] struct {
	Value T
	From  ID
}

// Effective is the configuration a node ends up with after inheritance.
type Effective struct {
	Flow Origin[FlowRef]
	Load Origin[Load]
}

// Effective walks up from the node to the nearest ancestor that defined
// each setting. The flow and the load are resolved independently.
func (c *Catalogue) Effective(id ID) (Effective, error) {
	if _, ok := c.nodes[id]; !ok {
		return Effective{}, fmt.Errorf("%w: %s", ErrNodeNotFound, id)
	}
	flow, ok := resolve(c, id, func(d definition) *FlowRef { return d.flow })
	if !ok {
		return Effective{}, fmt.Errorf("%w: flow of %s", ErrNoConfiguration, id)
	}
	load, ok := resolve(c, id, func(d definition) *Load { return d.load })
	if !ok {
		return Effective{}, fmt.Errorf("%w: load of %s", ErrNoConfiguration, id)
	}
	return Effective{Flow: flow, Load: load}, nil
}

func resolve[T any](c *Catalogue, id ID, pick func(definition) *T) (Origin[T], bool) {
	for {
		if v := pick(c.nodes[id]); v != nil {
			return Origin[T]{Value: *v, From: id}, true
		}
		parent, ok := id.Parent()
		if !ok {
			return Origin[T]{}, false
		}
		id = parent
	}
}
