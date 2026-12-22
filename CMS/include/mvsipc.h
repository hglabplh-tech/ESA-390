/* MVS guest IPC: private and named. See MVS-IPC.md and MVS-NAMED-IPC.md. */
#ifndef GUEST_MVSIPC_H
#define GUEST_MVSIPC_H
#include <esa390.h>
#define MVS_IPC_NOWAIT 1
#define MVS_PIPE_READ 1
#define MVS_PIPE_WRITE 2
#define MVS_PIPE_BOTH 3
int mvs_shm_create(int bytes);
void *mvs_shm_attach(int segment);
int mvs_shm_detach(int segment);
int mvs_shm_destroy(int segment);
int mvs_shm_cas(int segment, int offset, int expected, int replacement);
int mvs_pipe_create(int capacity);
int mvs_pipe_close(int pipe, int ends);
int mvs_pipe_read(int pipe, void *buffer, int count, int flags);
int mvs_pipe_write(int pipe, const void *buffer, int count, int flags);
int mvs_mq_create(int count, int max_message);
int mvs_mq_send(int queue, const void *buffer, int length, int flags);
int mvs_mq_receive(int queue, void *buffer, int capacity, int flags);
int mvs_mq_destroy(int queue);
/* Named resources within one active MVS IPL generation. */
int mvs_shm_named_create(const char *name, int bytes);
int mvs_shm_named_open(const char *name);
int mvs_shm_unlink(const char *name);
int mvs_pipe_named_create(const char *name, int capacity, int ends);
int mvs_pipe_named_open(const char *name, int ends);
int mvs_pipe_unlink(const char *name);
int mvs_mq_named_create(const char *name, int count, int max_message);
int mvs_mq_named_open(const char *name);
int mvs_mq_unlink(const char *name);
/* Close shared memory or queue; pipes use mvs_pipe_close. */
int mvs_named_close(int handle);
#endif
