cmake_minimum_required(VERSION 3.22)
project("shiorix_ai" LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# llama.cpp is fetched by android-app/scripts/fetch-llama.sh at a pinned commit.
set(LLAMA_SRC ${CMAKE_CURRENT_LIST_DIR}/../../../../llama.cpp)

# Only the library: no examples, tools, tests or the common helpers. Linked statically into one .so.
set(LLAMA_BUILD_COMMON   OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TESTS    OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TOOLS    OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_SERVER   OFF CACHE BOOL "" FORCE)
set(BUILD_SHARED_LIBS    OFF CACHE BOOL "" FORCE)
add_subdirectory(${LLAMA_SRC} llama-build)

add_library(shiorix_ai SHARED ai_translate.cpp)
target_include_directories(shiorix_ai PRIVATE
        ${LLAMA_SRC}/include
        ${LLAMA_SRC}/ggml/include)
target_link_libraries(shiorix_ai llama log)
