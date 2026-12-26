FROM ghcr.io/ggml-org/llama.cpp:server-cuda

ENV LLAMA_ARG_HF_REPO=ggml-org/Qwen2.5-VL-3B-Instruct-GGUF \
    LLAMA_ARG_HOST=0.0.0.0 \
    LLAMA_ARG_PORT=8080 \
    LLAMA_ARG_CTX_SIZE=8192 \
    LLAMA_CACHE=/models

VOLUME ["/models"]
EXPOSE 8080
