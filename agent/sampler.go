package main

import (
	"bufio"
	"os"
	"strconv"
	"strings"
	"sync"
	"syscall"
	"time"
)

const (
	sampleEvery = 10 * time.Second
	historyLen  = 8640 // 24 h at 10 s
)

// Point is one metrics sample.
type Point struct {
	T        int64   `json:"t"` // unix seconds
	CPU      float64 `json:"cpu"`
	MemUsed  uint64  `json:"memUsed"`
	MemTotal uint64  `json:"memTotal"`
	SwapUsed uint64  `json:"swapUsed"`
	SwapTot  uint64  `json:"swapTotal"`
	Load1    float64 `json:"load1"`
	Load5    float64 `json:"load5"`
	Load15   float64 `json:"load15"`
	DiskUsed uint64  `json:"diskUsed"`
	DiskTot  uint64  `json:"diskTotal"`
	RxBps    float64 `json:"rxBps"`
	TxBps    float64 `json:"txBps"`
	TempC    float64 `json:"tempC"` // 0 when unavailable
	Uptime   float64 `json:"uptime"`
}

type sampler struct {
	mu      sync.RWMutex
	ring    []Point
	prevCPU [2]uint64 // idle, total
	prevRx  uint64
	prevTx  uint64
	prevT   time.Time
}

func newSampler() *sampler { return &sampler{} }

func (s *sampler) run() {
	s.sample()
	t := time.NewTicker(sampleEvery)
	for range t.C {
		s.sample()
	}
}

func (s *sampler) sample() {
	now := time.Now()
	p := Point{T: now.Unix()}

	idle, total := readCPU()
	if s.prevCPU[1] != 0 && total > s.prevCPU[1] {
		dt := float64(total - s.prevCPU[1])
		di := float64(idle - s.prevCPU[0])
		p.CPU = (1 - di/dt) * 100
	}
	s.prevCPU = [2]uint64{idle, total}

	p.MemTotal, p.MemUsed, p.SwapTot, p.SwapUsed = readMem()
	p.Load1, p.Load5, p.Load15 = readLoad()
	p.DiskTot, p.DiskUsed = readDisk("/")
	p.TempC = readTemp()
	p.Uptime = readUptime()

	rx, tx := readNet()
	if !s.prevT.IsZero() {
		dt := now.Sub(s.prevT).Seconds()
		if dt > 0 && rx >= s.prevRx && tx >= s.prevTx {
			p.RxBps = float64(rx-s.prevRx) / dt
			p.TxBps = float64(tx-s.prevTx) / dt
		}
	}
	s.prevRx, s.prevTx, s.prevT = rx, tx, now

	s.mu.Lock()
	s.ring = append(s.ring, p)
	if len(s.ring) > historyLen {
		s.ring = s.ring[len(s.ring)-historyLen:]
	}
	s.mu.Unlock()
}

func (s *sampler) latest() Point {
	s.mu.RLock()
	defer s.mu.RUnlock()
	if len(s.ring) == 0 {
		return Point{}
	}
	return s.ring[len(s.ring)-1]
}

func (s *sampler) since(ts int64) []Point {
	s.mu.RLock()
	defer s.mu.RUnlock()
	out := make([]Point, 0, len(s.ring))
	for _, p := range s.ring {
		if p.T > ts {
			out = append(out, p)
		}
	}
	return out
}

func readCPU() (idle, total uint64) {
	f, err := os.Open("/proc/stat")
	if err != nil {
		return
	}
	defer f.Close()
	sc := bufio.NewScanner(f)
	if sc.Scan() {
		fs := strings.Fields(sc.Text())
		for i, v := range fs[1:] {
			n, _ := strconv.ParseUint(v, 10, 64)
			if i < 8 { // user..steal
				total += n
			}
			if i == 3 || i == 4 { // idle, iowait
				idle += n
			}
		}
	}
	return
}

func readMem() (total, used, swapTot, swapUsed uint64) {
	f, err := os.Open("/proc/meminfo")
	if err != nil {
		return
	}
	defer f.Close()
	m := map[string]uint64{}
	sc := bufio.NewScanner(f)
	for sc.Scan() {
		fs := strings.Fields(sc.Text())
		if len(fs) >= 2 {
			n, _ := strconv.ParseUint(fs[1], 10, 64)
			m[strings.TrimSuffix(fs[0], ":")] = n * 1024
		}
	}
	total = m["MemTotal"]
	used = total - m["MemAvailable"]
	swapTot = m["SwapTotal"]
	swapUsed = swapTot - m["SwapFree"]
	return
}

func readLoad() (a, b, c float64) {
	raw, err := os.ReadFile("/proc/loadavg")
	if err != nil {
		return
	}
	fs := strings.Fields(string(raw))
	if len(fs) >= 3 {
		a, _ = strconv.ParseFloat(fs[0], 64)
		b, _ = strconv.ParseFloat(fs[1], 64)
		c, _ = strconv.ParseFloat(fs[2], 64)
	}
	return
}

func readUptime() float64 {
	raw, err := os.ReadFile("/proc/uptime")
	if err != nil {
		return 0
	}
	fs := strings.Fields(string(raw))
	if len(fs) > 0 {
		v, _ := strconv.ParseFloat(fs[0], 64)
		return v
	}
	return 0
}

func readDisk(path string) (total, used uint64) {
	var st syscall.Statfs_t
	if err := syscall.Statfs(path, &st); err != nil {
		return
	}
	total = st.Blocks * uint64(st.Bsize)
	used = total - st.Bfree*uint64(st.Bsize)
	return
}

// readNet sums rx/tx bytes over physical-looking interfaces.
func readNet() (rx, tx uint64) {
	f, err := os.Open("/proc/net/dev")
	if err != nil {
		return
	}
	defer f.Close()
	sc := bufio.NewScanner(f)
	for sc.Scan() {
		line := sc.Text()
		i := strings.Index(line, ":")
		if i < 0 {
			continue
		}
		name := strings.TrimSpace(line[:i])
		if name == "lo" || strings.HasPrefix(name, "veth") || strings.HasPrefix(name, "docker") ||
			strings.HasPrefix(name, "br-") || strings.HasPrefix(name, "virbr") || strings.HasPrefix(name, "vnet") {
			continue
		}
		fs := strings.Fields(line[i+1:])
		if len(fs) >= 9 {
			r, _ := strconv.ParseUint(fs[0], 10, 64)
			t, _ := strconv.ParseUint(fs[8], 10, 64)
			rx += r
			tx += t
		}
	}
	return
}

func readTemp() float64 {
	var best float64
	for i := 0; i < 16; i++ {
		raw, err := os.ReadFile("/sys/class/thermal/thermal_zone" + strconv.Itoa(i) + "/temp")
		if err != nil {
			continue
		}
		v, _ := strconv.ParseFloat(strings.TrimSpace(string(raw)), 64)
		if v/1000 > best && v/1000 < 150 {
			best = v / 1000
		}
	}
	return best
}
