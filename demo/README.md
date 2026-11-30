# Eksperimen Penjadwalan CloudSim Plus (SA + OPT-2 & Discrete JAYA + 2-opt)

## Identitas Anggota — SOKA C Kelompok 4

| No | Nama Anggota | NRP |
| ---: | --- | :---: |
| 1 | **I Dewa Made Satya Raditya** | `5027231051` |
| 2 | **Ahmad Wildan Fawwaz** | `5027241001` |
| 3 | **Muhammad Rakha Hananditya Rauf** | `5027241015` |
| 4 | **Theodorus Aaron Ugraha** | `5027241056` |
| 5 | **M. Hikari Reiziq Rakhmadinta** | `5027241079` |

---

Aplikasi ini membandingkan penjadwalan cloudlet menggunakan dataset **GoCJ** dan
**NASA Ames** pada **CloudSim Plus** dengan dua kelompok eksperimen utama:

1. **Simulated Annealing (SA) & SA + OPT-2** (`com.example.App`) — kode yang sudah ada tetap dipertahankan tanpa perubahan.
2. **Discrete JAYA (DJAYA) & DJAYA + 2-opt** (`com.example.DjayaApp`) — implementasi baru berdasarkan referensi jurnal:
   > Mesut Gunduz, Murat Aslan (2021), *"DJAYA: A discrete Jaya algorithm for solving traveling salesman problem"*, Applied Soft Computing 105, 107275.

Aplikasi berjalan melalui wizard interaktif di terminal dan mengeksekusi hasil
pemetaan penjadwalan di simulator CloudSim Plus.

---

## Prasyarat

- JDK 17 ke atas (atau JDK 25 Temurin/OpenJDK); JRE saja tidak cukup untuk kompilasi.
- Apache Maven 3.10 atau versi kompatibel yang lebih baru.
- Koneksi internet saat build pertama untuk mengunduh dependensi Maven,
  termasuk CloudSim Plus 8.0.0.

### Instalasi pada Linux Fedora

1. Pasang paket **JDK (devel)** dan **Apache Maven** melalui `dnf` (paket JRE biasa tidak menyertakan compiler `javac`, sehingga pastikan memasang paket `-devel`):

   ```bash
   sudo dnf install java-25-openjdk-devel maven
   ```

   *(Jika `java-25-openjdk-devel` tidak tersedia di repositori Fedora Anda, Anda dapat menggunakan `sudo dnf install java-latest-openjdk-devel maven` atau `sudo dnf install java-21-openjdk-devel maven`).*

2. Verifikasi instalasi compiler Java dan Maven:

   ```bash
   java -version
   javac -version
   mvn -version
   ```

### Instalasi pada Windows

1. Pasang JDK 25 dari [Eclipse Temurin](https://adoptium.net/temurin/releases/?version=25)
   dengan installer Windows x64.
2. Unduh distribusi binary ZIP Maven dari
   [Apache Maven](https://maven.apache.org/download.cgi), lalu ekstrak, misalnya
   ke `C:\apache-maven-3.10.0`.
3. Buka **Environment Variables** pada Windows dan atur:
   - `JAVA_HOME` ke folder JDK, misalnya
     `C:\Program Files\Eclipse Adoptium\jdk-25.0.5.8-hotspot`.
   - Tambahkan `%JAVA_HOME%\bin` dan
     `C:\apache-maven-3.10.0\bin` ke `Path`.
4. Buka terminal baru (atau restart VS Code), lalu verifikasi:

   ```powershell
   java -version
   mvn -version
   ```

   Pastikan bagian `Java version` pada keluaran `mvn -version` menunjukkan JDK
   yang diinginkan. Maven menggunakan `JAVA_HOME`, jadi memeriksa `java -version`
   saja belum memastikan runtime Maven sudah benar.

CloudSim Plus tidak perlu dipasang secara terpisah. Dependensinya sudah
dideklarasikan di `pom.xml` dan akan diunduh oleh Maven.
Kode dikompilasi dengan target Java 17 agar kompatibel dengan Java 17 ke atas;
JDK 25 dapat dipakai sebagai runtime Maven.

---

## Build, Test, dan Cara Menjalankan Simulasi

Jalankan seluruh perintah dari dalam folder `demo`:

```powershell
cd C:\projects\SA_OPT2\demo
mvn clean test
mvn clean compile
```

### 1. Menjalankan Simulasi Discrete JAYA (DJAYA) + 2-opt

Untuk menjalankan wizard simulasi **Discrete JAYA + 2-opt**, gunakan main class `com.example.DjayaApp`:

```powershell
mvn org.codehaus.mojo:exec-maven-plugin:3.5.0:java "-Dexec.mainClass=com.example.DjayaApp"
```

Atau pada Linux / macOS:

```bash
cd demo
mvn org.codehaus.mojo:exec-maven-plugin:3.5.0:java -Dexec.mainClass=com.example.DjayaApp
```

Wizard interaktif `DjayaApp` akan menampilkan pilihan berikut:

1. **Pilih skenario (1–4)**:
   - `1) GoCJ 500 Task x 50 VM`
   - `2) GoCJ 1000 Task x 50 VM`
   - `3) GoCJ 750 Task x 10 VM`
   - `4) NASA Ames 750 Job x 50 VM`
2. **Pilih algoritma (1–3)**:
   - `1) Baseline (Round Robin broker)` — menyerahkan pemetaan cloudlet ke broker default CloudSim Plus.
   - `2) Discrete JAYA (DJAYA)` — mencari pemetaan cloudlet ke VM menggunakan algoritma Discrete JAYA.
   - `3) Discrete JAYA + 2-opt (DJAYA + OPT-2)` — menjalankan Discrete JAYA, lalu menyempurnakan solusi terbaiknya menggunakan local search 2-opt.
3. **Pilih seed (1–10)**:
   - Bilangan bulat `1–10` untuk generator angka acak agar eksperimen dapat direproduksi secara konsisten.

### 2. Menjalankan Website Dashboard Interaktif (SA + OPT-2 & DJAYA + 2-opt Web Workbench)

Project ini dilengkapi dengan **Web Dashboard Interaktif** bergaya *technical research workbench* yang mendukung penuh **Simulated Annealing (SA) + OPT-2** maupun **Discrete JAYA (DJAYA) + 2-opt**:
- **Modul SA + OPT-2**: Konfigurasi parameter Suhu Awal ($T_0$), Suhu Minimum ($T_{\min}$), Laju Pendinginan ($\alpha$), dan Iterasi per Suhu, dilengkapi grafik kurva pendinginan Metropolis, telemetri *Improving Moves ($\Delta E < 0$)* vs *Metropolis Escapes ($\exp(-\Delta E / T) > r$)*, serta visualisasi pertukaran *OPT-2*.
- **Modul DJAYA + 2-opt**: Konfigurasi 8 mode operator transformasi (Tabel 2 jurnal), ukuran populasi ($N$), *Search Tendency* ($ST1$ & $ST2$), kurva konvergensi, serta rasio seleksi adaptif *Roulette Wheel* (**Swap, Shift, Symmetry**).
- **Modul Head-to-Head Benchmark**: Membandingkan langsung **Baseline**, **SA**, **SA + OPT-2**, **DJAYA**, dan **DJAYA + 2-opt** pada skenario dan seed yang sama.

#### A. Menjalankan dengan Live Java CloudSim Plus Backend (`DjayaWebApp` atau `SaWebApp`)

Dari dalam folder `demo`, jalankan salah satu perintah berikut:

- **Linux Fedora / macOS:**
  ```bash
  cd demo
  # Menjalankan Web Workbench (mendukung SA + OPT-2 dan DJAYA + 2-opt):
  mvn org.codehaus.mojo:exec-maven-plugin:3.5.0:java -Dexec.mainClass=com.example.DjayaWebApp
  # Atau menggunakan entry point SaWebApp:
  mvn org.codehaus.mojo:exec-maven-plugin:3.5.0:java -Dexec.mainClass=com.example.SaWebApp
  ```
- **Windows PowerShell:**
  ```powershell
  cd demo
  mvn org.codehaus.mojo:exec-maven-plugin:3.5.0:java "-Dexec.mainClass=com.example.DjayaWebApp"
  # Atau menggunakan entry point SaWebApp:
  mvn org.codehaus.mojo:exec-maven-plugin:3.5.0:java "-Dexec.mainClass=com.example.SaWebApp"
  ```

Kemudian buka browser dan akses:
```text
http://localhost:8080
```

#### B. Menjalankan Dashboard Secara Standalone di Browser

Jika ingin membuka tampilan website secara langsung tanpa menjalankan Maven terlebih dahulu, dashboard juga dilengkapi *standalone browser simulation engine*:

```bash
# Dari root folder project:
python3 -m http.server 8080 --directory web
```
Lalu buka `http://localhost:8080` di browser (atau buka file [src/main/resources/web/index.html](src/main/resources/web/index.html) secara langsung).

### 3. Menjalankan Simulasi Simulated Annealing (SA) + OPT-2 (Project Awal)

Untuk menjalankan wizard **Simulated Annealing + OPT-2** yang sudah ada sebelumnya, gunakan main class `com.example.App`:

```powershell
mvn org.codehaus.mojo:exec-maven-plugin:3.5.0:java "-Dexec.mainClass=com.example.App"
```

---

## Pilihan Skenario

| Pilihan | Skenario | Task/job | VM | Dataset |
| ---: | --- | ---: | ---: | --- |
| 1 | GoCJ 500 Task x 50 VM | 500 | 50 | GoCJ 500 |
| 2 | GoCJ 1000 Task x 50 VM | 1.000 | 50 | GoCJ 1000 |
| 3 | GoCJ 750 Task x 10 VM | 750 | 10 | GoCJ 750 |
| 4 | NASA Ames 750 Job x 50 VM | 750 | 50 | 750 job valid pertama dari NASA SWF |

---

## Cara Kerja Discrete JAYA (DJAYA) + 2-opt

Implementasi `DiscreteJaya` dan `HybridDiscreteJayaOpt2` mengadaptasi metodologi pada jurnal **Gunduz & Aslan (2021)** ke dalam permasalahan penjadwalan diskrit Cloudlet-ke-VM pada CloudSim Plus.

### 1. Representasi Solusi dan Fungsi Objektif

Setiap individu $X_k$ dalam populasi berukuran $N$ direpresentasikan sebagai vektor diskrit berdimensi $D$ (jumlah cloudlet), di mana setiap elemen memetakan sebuah cloudlet ke indeks salah satu VM ($0 \dots M-1$). Panjang cloudlet dinyatakan dalam MI (*Million Instructions*). Fungsi objektif (fitness) yang diminimalkan adalah estimasi *makespan*:

```text
estimasi VM v = max(
    total MI pada v / (MIPS v x jumlah PE v),
    cloudlet terpanjang pada v / MIPS v
)
fitness = nilai estimasi VM terbesar
```

### 2. Inisialisasi Populasi (Nearest Neighbor / Greedy + Random)

Sesuai **Section 3.3 & Fig. 5** pada jurnal referensi:
- **Individu pertama ($k = 0$)**: Dibangkitkan secara konstruktif menggunakan pendekatan *Nearest Neighbor / Greedy heuristic* (`nearestNeighborSolution()`), yaitu menempatkan setiap cloudlet secara bertahap pada VM yang memberikan tambahan waktu selesai (*completion time*) paling minimum.
- **$N - 1$ individu lainnya ($k = 1 \dots N-1$)**: Dibangkitkan secara acak di dalam ruang pencarian (`randomSolution()`).
- Pada setiap generasi, algoritma menentukan individu dengan fitness terbaik (**Best**) dan individu dengan fitness terburuk (**Worst**).

### 3. Pemilihan Solusi Induk dengan Parameter Search Tendency ($ST1$ & $ST2$)

Untuk menyeimbangkan *exploration* dan *exploitation*, DJAYA menggunakan dua parameter *Search Tendency* ($ST1$ dan $ST2 \in [0, 1]$) sesuai flowchart **Fig. 5** jurnal:
- Jika `Rand() <= ST1`: solusi saat ini ($X_k$) dipilih sebagai basis pembuatan kandidat solusi $X'_k$.
- Jika `Rand() > ST1` dan `Rand() <= ST2`: solusi **Best** dipilih sebagai basis pembuatan kandidat solusi $X'_k$.
- Jika `Rand() > ST1` dan `Rand() > ST2`: solusi **Worst** dipilih sebagai basis pembuatan kandidat solusi $X'_k$.

Berdasarkan hasil analisis parameter pada **Section 4.1 (Tabel 3, 4, dan 5)** jurnal referensi, konfigurasi optimal yang digunakan adalah:
- Ukuran populasi ($N$) = `20`
- $ST1$ = `0.5`
- $ST2$ = `0.5`
- Maksimum evaluasi fungsi ($MaxFEs$) = `20.000`

### 4. Tiga Operator Transformasi & Roulette Wheel Selection (Combined 2)

Karena ruang pencarian bersifat diskrit, pembaruan posisi dilakukan menggunakan tiga operator transformasi (**Section 3.3, Fig. 2–4**) yang mendukung 8 mode kombinasi (`TransformationMode`), dengan mode terbaik **Combined 2 (Roulette Wheel Selection)** sebagai default:

1. **Swap Transformation (Fig. 2)**: Memilih dua posisi cloudlet secara acak dari $1 \dots D$, lalu menukar assignment VM pada kedua posisi tersebut (serta mengarahkan menuju *Best* / menjauhi *Worst* apabila kedua posisi memiliki VM yang identik).
2. **Shift Transformation (Fig. 3)**: Memilih dua posisi acak $x$ dan $y$. Nilai assignment pada posisi $x$ disimpan, seluruh elemen pada rentang $[x, y]$ digeser satu posisi ke kiri, lalu nilai yang disimpan ditempatkan pada posisi $y$.
3. **Symmetry Transformation (Fig. 4)**: Memilih dua sub-sekuens berurutan yang tidak tumpang tindih secara acak, membalik (*inverse*) urutan masing-masing sub-sekuens, lalu menukar posisi kedua sub-sekuens tersebut untuk menghasilkan perubahan eksplorasi yang besar.

Pada mode **Combined 2 (Roulette Wheel Selection)**, ketiga operator dimulai dengan bobot peluang seleksi yang sama ($1/3$). Setiap kali suatu operator berhasil menghasilkan kandidat solusi $X'_k$ yang lebih baik daripada $X_k$ ($f(X'_k) < f(X_k)$), individu $X_k$ diperbarui dengan $X'_k$ dan bobot keberhasilan operator tersebut ditingkatkan secara adaptif.

### 5. Penyempurnaan dengan Local Search 2-opt

Setelah kondisi terminasi DJAYA terpenuhi, algoritma **DJAYA + 2-opt** (`HybridDiscreteJayaOpt2`) menerapkan local search **2-opt** pada individu terbaik (*Best*) yang dihasilkan DJAYA (**Fig. 5**):
- Algoritma memeriksa pasangan cloudlet yang berada pada VM berbeda, mengevaluasi perubahan *makespan* secara inkremental jika assignment VM keduanya dipertukarkan, dan menerapkan pertukaran terbaik yang menurunkan *makespan*.
- Proses diulang hingga mencapai optimum lokal (tidak ada lagi pertukaran 2-opt yang dapat memperbaiki *makespan*).

---

## Cara Kerja SA + OPT-2 (Project Awal)

### Tahap 1 — Simulated Annealing

1. SA membuat assignment awal secara acak.
2. Pada setiap langkah, SA memilih satu cloudlet dan mengusulkan VM secara
   acak sebagai tetangganya.
3. Assignment yang menurunkan fitness diterima. Assignment yang lebih buruk
   masih dapat diterima dengan probabilitas `exp(-delta / suhu)`, agar pencarian
   tidak langsung terjebak pada optimum lokal.
4. Suhu diturunkan setiap iterasi luar. Parameter saat ini: suhu awal `100`,
   suhu minimum `0.001`, laju pendinginan `0.95`, dan `100` percobaan per suhu.
5. SA mengembalikan assignment terbaik yang ditemukan. Generator acaknya memakai
   seed dari wizard.

### Tahap 2 — Local Search OPT-2

OPT-2 memulai dari solusi terbaik SA. Untuk setiap pasangan cloudlet yang
berada pada VM berbeda, algoritma menukar assignment VM keduanya dan
menghitung fitness hasil pertukaran. Pada setiap putaran, algoritma memilih
pertukaran terbaik yang memperbaiki fitness, lalu mengulang pencarian.
Proses berhenti ketika tidak ada pertukaran pasangan yang dapat memperbaiki
solusi.

---

## Infrastruktur Simulasi

- VM dibuat berulang dalam urutan tipe berikut:

  | Tipe | MIPS per core | PE |
  | --- | ---: | ---: |
  | V1 | 500 | 1 |
  | V2 | 800 | 1 |
  | V3 | 1.000 | 2 |
  | V4 | 1.300 | 2 |
  | V5 | 1.600 | 3 |

- Datacenter memiliki 20 host, masing-masing 6 PE; 10 host memakai 2.000 MIPS
  per PE dan 10 host memakai 2.500 MIPS per PE.
- Cloudlet memakai satu PE dan scheduler cloudlet VM memakai
  `CloudletSchedulerSpaceShared`.

## Dataset dan Hasil

Nilai GoCJ dibaca sebagai panjang cloudlet dalam MI. Untuk NASA SWF, runtime
dan jumlah prosesor diubah menjadi cloudlet satu-PE dengan panjang:

```text
max(runtime dalam detik, 1)
  x max(prosesor dialokasikan, prosesor diminta, 1)
  x 1000 MI
```

Sumber, atribusi, dan detail dataset tersedia di
[data/SOURCES.md](src/main/resources/data/SOURCES.md).

Setelah simulasi selesai, aplikasi menampilkan tabel CloudSim Plus per cloudlet,
lalu ringkasan skenario, algoritma, seed, jumlah cloudlet yang selesai, dan
makespan aktual. Skenario dengan 1.000 task akan menghasilkan tabel yang
panjang di terminal.
