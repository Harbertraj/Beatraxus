# whisper.cpp v1.9.6 hands its abort callback to no graph that runs through the scheduler (encoder and decoder), so Stop
# only took effect after the whole encoder pass: a minute or more with the bigger models on a phone. This lets that
# function see the callback set by whisper_jni.cpp, which ggml then checks between operations.
function(beatraxus_patch_whisper_abort source_dir)
    set(file "${source_dir}/src/whisper.cpp")
    file(READ "${file}" code)
    if(code MATCHES "beatraxus_abort_callback")
        return()
    endif()

    set(head "static bool ggml_graph_compute_helper(\n      ggml_backend_sched_t   sched,")
    set(threads "            fn_set_n_threads(backend, n_threads);\n        }\n")
    foreach(anchor head threads)
        string(FIND "${code}" "${${anchor}}" at)
        if(at EQUAL -1)
            message(FATAL_ERROR "Whisper abort patch no longer fits ${file}; check patch_abort.cmake")
        endif()
    endforeach()

    string(REPLACE "${head}"
        "thread_local ggml_abort_callback beatraxus_abort_callback = nullptr;\nthread_local void * beatraxus_abort_data = nullptr;\n\n${head}"
        code "${code}")
    string(REPLACE "${threads}"
        "${threads}\n        auto * fn_set_abort = (ggml_backend_set_abort_callback_t) ggml_backend_reg_get_proc_address(reg, \"ggml_backend_set_abort_callback\");\n        if (fn_set_abort) {\n            fn_set_abort(backend, beatraxus_abort_callback, beatraxus_abort_data);\n        }\n"
        code "${code}")
    file(WRITE "${file}" "${code}")
endfunction()
