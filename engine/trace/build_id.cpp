#include "trace/build_id.h"

#include <elf.h>
#include <link.h>

#include <array>
#include <cstdint>
#include <cstdio>
#include <cstring>

namespace zenezing::trace {

namespace {

constexpr uint32_t kBuildIdNoteType = 3;  // NT_GNU_BUILD_ID
constexpr std::array<char, 4> kBuildIdNoteName{'G', 'N', 'U', '\0'};

struct Search {
    uintptr_t address;  // an address inside the wanted binary
    std::string id;
};

size_t aligned4(size_t size) { return (size + 3) & ~static_cast<size_t>(3); }

// The loaded binary whose PT_LOAD segments hold `search.address`: its build-id note, read from its PT_NOTE segments.
int find_note(dl_phdr_info* info, size_t, void* data) {
    Search& search = *static_cast<Search*>(data);
    bool contains = false;
    for (int i = 0; i < info->dlpi_phnum; i++) {
        const ElfW(Phdr)& header = info->dlpi_phdr[i];
        uintptr_t start = info->dlpi_addr + header.p_vaddr;
        if (header.p_type == PT_LOAD && search.address >= start && search.address < start + header.p_memsz)
            contains = true;
    }
    if (!contains) return 0;
    for (int i = 0; i < info->dlpi_phnum; i++) {
        const ElfW(Phdr)& header = info->dlpi_phdr[i];
        if (header.p_type != PT_NOTE) continue;
        const char* at = reinterpret_cast<const char*>(info->dlpi_addr + header.p_vaddr);
        const char* end = at + header.p_memsz;
        while (at + sizeof(ElfW(Nhdr)) <= end) {
            const ElfW(Nhdr)& note = *reinterpret_cast<const ElfW(Nhdr)*>(at);
            const char* name = at + sizeof(ElfW(Nhdr));
            const unsigned char* desc = reinterpret_cast<const unsigned char*>(name + aligned4(note.n_namesz));
            if (note.n_type == kBuildIdNoteType && note.n_namesz == kBuildIdNoteName.size() &&
                std::memcmp(name, kBuildIdNoteName.data(), kBuildIdNoteName.size()) == 0) {
                std::array<char, 3> hex{};
                for (uint32_t b = 0; b < note.n_descsz; b++) {
                    std::snprintf(hex.data(), hex.size(), "%02x", desc[b]);
                    search.id += hex.data();
                }
                return 1;
            }
            at = reinterpret_cast<const char*>(desc) + aligned4(note.n_descsz);
        }
    }
    return 1;
}

}  // namespace

std::string own_build_id() {
    Search search{reinterpret_cast<uintptr_t>(&own_build_id), {}};
    dl_iterate_phdr(find_note, &search);
    return search.id;
}

}  // namespace zenezing::trace
