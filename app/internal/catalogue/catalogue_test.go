package catalogue

import (
	"encoding/json"
	"errors"
	"os"
	"testing"
)

// fixture mirrors testdata/catalogue.json, shared with the Kotlin tests.
type fixture struct {
	Registry Registry `json:"registry"`
	Flows    []struct {
		Name    string `json:"name"`
		Version int    `json:"version"`
		Steps   []struct {
			Step string `json:"step"`
			Impl string `json:"impl"`
		} `json:"steps"`
	} `json:"flows"`
	Nodes       []ID `json:"nodes"`
	Definitions []struct {
		ID   ID     `json:"id"`
		Flow string `json:"flow"`
		Load *struct {
			Layout string `json:"layout"`
			Gzip   bool   `json:"gzip"`
		} `json:"load"`
	} `json:"definitions"`
	Effective []struct {
		ID       ID     `json:"id"`
		Flow     string `json:"flow"`
		FlowFrom ID     `json:"flowFrom"`
		Steps    int    `json:"steps"`
		Load     Load   `json:"load"`
		LoadFrom ID     `json:"loadFrom"`
	} `json:"effective"`
	Impact []struct {
		Node     ID     `json:"node"`
		Kind     string `json:"kind"`
		Affected []ID   `json:"affected"`
	} `json:"impact"`
}

// loadCatalogue builds the 30-node test catalogue from the fixture.
func loadCatalogue(t *testing.T) (*Catalogue, *Library, fixture) {
	t.Helper()
	raw, err := os.ReadFile("../../../testdata/catalogue.json")
	if err != nil {
		t.Fatal(err)
	}
	var fx fixture
	if err := json.Unmarshal(raw, &fx); err != nil {
		t.Fatal(err)
	}

	lib := NewLibrary(fx.Registry)
	for _, f := range fx.Flows {
		flow := Flow{Ref: FlowRef{f.Name, f.Version}}
		for _, s := range f.Steps {
			flow.Steps = append(flow.Steps, Step{s.Step, s.Impl})
		}
		if err := lib.Register(flow); err != nil {
			t.Fatal(err)
		}
	}

	cat := New(lib)
	for _, id := range fx.Nodes { // the fixture lists parents before children
		var err error
		if parent, ok := id.Parent(); ok {
			_, err = cat.AddChild(parent, id.Code())
		} else {
			_, err = cat.AddFund(id.Code())
		}
		if err != nil {
			t.Fatal(err)
		}
	}
	for _, d := range fx.Definitions {
		if d.Flow != "" {
			ref, err := ParseFlowRef(d.Flow)
			if err != nil {
				t.Fatal(err)
			}
			if err := cat.SetFlow(d.ID, ref); err != nil {
				t.Fatal(err)
			}
		}
		if d.Load != nil {
			if err := cat.SetLoad(d.ID, Load{d.Load.Layout, d.Load.Gzip}); err != nil {
				t.Fatal(err)
			}
		}
	}
	return cat, lib, fx
}

func TestEffectiveMatchesFixture(t *testing.T) {
	cat, lib, fx := loadCatalogue(t)
	if len(fx.Effective) != 16 {
		t.Fatalf("fixture has %d modalities, want 16", len(fx.Effective))
	}
	for _, want := range fx.Effective {
		t.Run(string(want.ID), func(t *testing.T) {
			got, err := cat.Effective(want.ID)
			if err != nil {
				t.Fatal(err)
			}
			if got.Flow.Value.String() != want.Flow || got.Flow.From != want.FlowFrom {
				t.Errorf("flow = %s from %s, want %s from %s", got.Flow.Value, got.Flow.From, want.Flow, want.FlowFrom)
			}
			if got.Load.Value != want.Load || got.Load.From != want.LoadFrom {
				t.Errorf("load = %+v from %s, want %+v from %s", got.Load.Value, got.Load.From, want.Load, want.LoadFrom)
			}
			flow, err := lib.Lookup(got.Flow.Value)
			if err != nil {
				t.Fatal(err)
			}
			if len(flow.Steps) != want.Steps {
				t.Errorf("steps = %d, want %d", len(flow.Steps), want.Steps)
			}
		})
	}
}

// If a fund's definition changes, only whoever inherits it is affected.
func TestImpactOfChangingAFund(t *testing.T) {
	cat, _, fx := loadCatalogue(t)
	for _, tt := range fx.Impact {
		t.Run(string(tt.Node)+"/"+tt.Kind, func(t *testing.T) {
			var got []ID
			for _, e := range fx.Effective {
				eff, err := cat.Effective(e.ID)
				if err != nil {
					t.Fatal(err)
				}
				from := eff.Flow.From
				if tt.Kind == "load" {
					from = eff.Load.From
				}
				if from == tt.Node {
					got = append(got, e.ID)
				}
			}
			if len(got) != len(tt.Affected) {
				t.Fatalf("affected = %v, want %v", got, tt.Affected)
			}
			for i := range got {
				if got[i] != tt.Affected[i] {
					t.Errorf("affected[%d] = %s, want %s", i, got[i], tt.Affected[i])
				}
			}
		})
	}
}

func TestRemoveFlowReturnsSubtreeToTheFund(t *testing.T) {
	cat, _, _ := loadCatalogue(t)
	const id = ID("F1-P2-PR2-M1")

	before, _ := cat.Effective(id)
	if before.Flow.Value.String() != "default/v2" || before.Flow.From != "F1-P2" {
		t.Fatalf("before: flow = %s from %s", before.Flow.Value, before.Flow.From)
	}
	if err := cat.RemoveFlow("F1-P2"); err != nil {
		t.Fatal(err)
	}
	after, _ := cat.Effective(id)
	if after.Flow.Value.String() != "default/v1" || after.Flow.From != "F1" {
		t.Errorf("after: flow = %s from %s, want default/v1 from F1", after.Flow.Value, after.Flow.From)
	}
}

func TestNewFlowVersionAffectsNobody(t *testing.T) {
	cat, lib, fx := loadCatalogue(t)
	v3 := Flow{Ref: FlowRef{"default", 3}, Steps: []Step{{"funding-request", "rest"}}}
	if err := lib.Register(v3); err != nil {
		t.Fatal(err)
	}
	for _, want := range fx.Effective {
		got, _ := cat.Effective(want.ID)
		if got.Flow.Value.String() != want.Flow {
			t.Errorf("%s: flow = %s, want %s", want.ID, got.Flow.Value, want.Flow)
		}
	}
}

func TestCatalogueErrors(t *testing.T) {
	newCat := func() *Catalogue {
		lib := NewLibrary(Registry{"request": {"rest"}})
		_ = lib.Register(Flow{Ref: FlowRef{"default", 1}, Steps: []Step{{"request", "rest"}}})
		cat := New(lib)
		f, _ := cat.AddFund("F1")
		p, _ := cat.AddChild(f, "P1")
		pr, _ := cat.AddChild(p, "PR1")
		_, _ = cat.AddChild(pr, "M1")
		return cat
	}
	tests := []struct {
		name string
		do   func(*Catalogue) error
		want error
	}{
		{"invalid code", func(c *Catalogue) error { _, err := c.AddFund("F-1"); return err }, ErrInvalidCode},
		{"empty code", func(c *Catalogue) error { _, err := c.AddFund(""); return err }, ErrInvalidCode},
		{"duplicate fund", func(c *Catalogue) error { _, err := c.AddFund("F1"); return err }, ErrDuplicateCode},
		{"duplicate child", func(c *Catalogue) error { _, err := c.AddChild("F1", "P1"); return err }, ErrDuplicateCode},
		{"unknown parent", func(c *Catalogue) error { _, err := c.AddChild("F9", "P1"); return err }, ErrNodeNotFound},
		{"child of a modality", func(c *Catalogue) error { _, err := c.AddChild("F1-P1-PR1-M1", "X"); return err }, ErrWrongLevel},
		{"set flow on unknown node", func(c *Catalogue) error { return c.SetFlow("F9", FlowRef{"default", 1}) }, ErrNodeNotFound},
		{"set unregistered flow", func(c *Catalogue) error { return c.SetFlow("F1", FlowRef{"default", 2}) }, ErrFlowNotFound},
		{"set unknown layout", func(c *Catalogue) error { return c.SetLoad("F1", Load{Layout: "csv"}) }, ErrInvalidLayout},
		{"remove flow of the fund", func(c *Catalogue) error { return c.RemoveFlow("F1") }, ErrOnlyBelowFund},
		{"remove load of the fund", func(c *Catalogue) error { return c.RemoveLoad("F1") }, ErrOnlyBelowFund},
		{"remove flow that was never set", func(c *Catalogue) error { return c.RemoveFlow("F1-P1") }, ErrNoDefinition},
		{"effective of unknown node", func(c *Catalogue) error { _, err := c.Effective("F9"); return err }, ErrNodeNotFound},
		{"effective with no definition", func(c *Catalogue) error { _, err := c.Effective("F1-P1"); return err }, ErrNoConfiguration},
	}
	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			if err := tt.do(newCat()); !errors.Is(err, tt.want) {
				t.Errorf("err = %v, want %v", err, tt.want)
			}
		})
	}
}

func TestLibraryRegister(t *testing.T) {
	reg := Registry{"request": {"rest", "file"}, "pay": {"rest"}}
	ok := Flow{Ref: FlowRef{"default", 1}, Steps: []Step{{"request", "rest"}, {"pay", "rest"}}}
	tests := []struct {
		name string
		flow Flow
		want error
	}{
		{"valid", ok, nil},
		{"already registered", ok, ErrFlowAlreadyExists},
		{"no name", Flow{Ref: FlowRef{"", 1}, Steps: ok.Steps}, ErrInvalidFlowRef},
		{"version zero", Flow{Ref: FlowRef{"x", 0}, Steps: ok.Steps}, ErrInvalidFlowRef},
		{"no steps", Flow{Ref: FlowRef{"x", 1}}, ErrFlowWithoutSteps},
		{"unknown step", Flow{Ref: FlowRef{"x", 1}, Steps: []Step{{"settle", "rest"}}}, ErrUnknownStep},
		{"unknown implementation", Flow{Ref: FlowRef{"x", 1}, Steps: []Step{{"pay", "file"}}}, ErrUnknownImpl},
		{"repeated step", Flow{Ref: FlowRef{"x", 1}, Steps: []Step{{"pay", "rest"}, {"pay", "rest"}}}, ErrRepeatedStep},
	}
	lib := NewLibrary(reg) // shared: "already registered" depends on "valid" running first
	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			if err := lib.Register(tt.flow); !errors.Is(err, tt.want) {
				t.Errorf("err = %v, want %v", err, tt.want)
			}
		})
	}
}

func TestParseFlowRef(t *testing.T) {
	tests := []struct {
		in      string
		want    FlowRef
		wantErr bool
	}{
		{"default/v1", FlowRef{"default", 1}, false},
		{"direct-payment/v12", FlowRef{"direct-payment", 12}, false},
		{"default", FlowRef{}, true},
		{"default/v", FlowRef{}, true},
		{"default/v0", FlowRef{}, true},
		{"/v1", FlowRef{}, true},
	}
	for _, tt := range tests {
		t.Run(tt.in, func(t *testing.T) {
			got, err := ParseFlowRef(tt.in)
			if (err != nil) != tt.wantErr || got != tt.want {
				t.Errorf("ParseFlowRef(%q) = %v, %v", tt.in, got, err)
			}
			if err != nil && !errors.Is(err, ErrInvalidFlowRef) {
				t.Errorf("err = %v, want ErrInvalidFlowRef", err)
			}
		})
	}
}
